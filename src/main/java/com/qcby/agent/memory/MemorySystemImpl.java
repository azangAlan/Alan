package com.qcby.agent.memory;

import com.qcby.agent.entity.LongTermMemory;
import com.qcby.agent.llm.LlmClient;
import com.qcby.agent.mapper.MemorySyncMapper;
import com.qcby.agent.rag.VectorMath;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Slf4j
@Component
public class MemorySystemImpl implements MemorySystem {

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private LlmClient llmClient;

    @Autowired
    private MemorySyncMapper memorySyncMapper;

    @Value("${app.agent.max-messages:20}")
    private Integer maxMessages;

    private static final int SUMMARY_THRESHOLD = 15;
    private static final int KEEP_RECENT = 6;

    private static final String SHORT_TERM_PREFIX = "agent:short_term:";
    private static final String ENTITY_PREFIX = "agent:entity:";
    private static final String SUMMARY_PREFIX = "agent:summary:";

    private static final Pattern SESSION_ID_PATTERN = Pattern.compile("^(\\d+)_(.+)$");
    private static final Pattern SESSION_ID_IN_META = Pattern.compile("sessionId=([^,&\\s]+)");

    @Override
    public List<String> getShortTermMemory(String sessionId) {
        String key = SHORT_TERM_PREFIX + sessionId;
        List<String> messages = redisTemplate.opsForList().range(key, 0, -1);
        return messages != null ? messages : new ArrayList<>();
    }

    @Override
    public void addShortTermMemory(String sessionId, String role, String content) {
        String key = SHORT_TERM_PREFIX + sessionId;
        String message = role + ": " + content;
        redisTemplate.opsForList().rightPush(key, message);

        long size = redisTemplate.opsForList().size(key);
        if (size > maxMessages) {
            redisTemplate.opsForList().leftPop(key);
        }

        try {
            ParsedSession parsed = parseSession(sessionId);
            memorySyncMapper.insertRecord(
                    parsed.userId,
                    sessionId,
                    parsed.conversationId,
                    "SHORT_TERM",
                    LocalDateTime.now()
            );
        } catch (Exception e) {
            log.warn("Write SHORT_TERM memory_sync failed: {}", e.getMessage());
        }

        if (size >= SUMMARY_THRESHOLD) {
            summarizeOldMessages(sessionId);
        }
    }

    private void summarizeOldMessages(String sessionId) {
        try {
            String key = SHORT_TERM_PREFIX + sessionId;
            List<String> messages = redisTemplate.opsForList().range(key, 0, -1);
            if (messages == null || messages.size() < SUMMARY_THRESHOLD) return;

            int total = messages.size();
            int oldCount = total - KEEP_RECENT;
            if (oldCount <= 0) return;

            List<String> oldMessages = messages.subList(0, oldCount);
            String oldText = String.join("\n", oldMessages);

            log.info("Summarizing {} old messages for session {}", oldCount, sessionId);

            String summaryPrompt = "Summarize the following conversation into a concise context paragraph. "
                    + "Keep key facts, user preferences, and conclusions. Be brief (max 200 words).\n\n"
                    + oldText;
            String summary = llmClient.chat(null, sessionId, summaryPrompt);

            if (summary == null || summary.isBlank()) {
                log.warn("Summary returned empty, skipping compression");
                return;
            }

            for (int i = 0; i < oldCount; i++) {
                redisTemplate.opsForList().leftPop(key);
            }

            String summaryMessage = "system: [Summary of earlier conversation] " + summary;
            redisTemplate.opsForList().leftPush(key, summaryMessage);

            redisTemplate.opsForValue().set(SUMMARY_PREFIX + sessionId, summary);

            log.info("Compressed {} old messages into 1 summary (session={})", oldCount, sessionId);
        } catch (Exception e) {
            log.warn("Failed to summarize old messages: {}", e.getMessage());
        }
    }

    @Override
    public void clearShortTermMemory(String sessionId) {
        String key = SHORT_TERM_PREFIX + sessionId;
        redisTemplate.delete(key);
        String summaryKey = SUMMARY_PREFIX + sessionId;
        redisTemplate.delete(summaryKey);
    }

    @Override
    public void clearAllMemory(Integer userId, String conversationId) {
        String uid = (userId == null) ? "0" : String.valueOf(userId);
        String cid = (conversationId == null || conversationId.isBlank()) ? "default" : conversationId;
        String sessionId = uid + "_" + cid;

        String shortTermKey = SHORT_TERM_PREFIX + sessionId;
        redisTemplate.delete(shortTermKey);

        String summaryKey = SUMMARY_PREFIX + sessionId;
        redisTemplate.delete(summaryKey);

        String entityKey = ENTITY_PREFIX + uid;
        redisTemplate.delete(entityKey);

        try {
            Criteria criteria = new Criteria().orOperator(
                Criteria.where("metadata").regex("sessionId=" + sessionId),
                Criteria.where("metadata").regex(".*" + sessionId + ".*")
            );
            Query query = new Query(criteria);
            mongoTemplate.remove(query, LongTermMemory.class);
        } catch (Exception e) {
            log.warn("Failed to clean long-term memories for session {}: {}", sessionId, e.getMessage());
        }

        try {
            memorySyncMapper.deleteByUserAndConversation(userId, cid);
        } catch (Exception e) {
            log.warn("Delete memory_sync failed: userId={}, conversationId={}, error={}",
                    userId, cid, e.getMessage());
        }

        log.info("Cleared all memory for session={}, userId={}", sessionId, userId);
    }

    @Override
    public List<String> retrieveLongTermMemory(Integer userId, String query, int topK) {
        try {
            float[] queryVector = llmClient.embed(query);
            if (queryVector.length == 0) {
                log.warn("Query embedding is empty, falling back to latest memories");
                return retrieveLatestMemories(userId, topK);
            }

            Query queryObj = new Query(Criteria.where("userId").is(userId));
            List<LongTermMemory> memories = mongoTemplate.find(queryObj, LongTermMemory.class);

            if (memories.isEmpty()) {
                log.info("No long-term memories for user {}", userId);
                return new ArrayList<>();
            }

            List<Map.Entry<LongTermMemory, Double>> scored = new ArrayList<>();
            for (LongTermMemory memory : memories) {
                if (memory.getVector() == null || memory.getVector().isEmpty()) {
                    continue;
                }
                double similarity = VectorMath.cosineSimilarity(queryVector, memory.getVector());
                scored.add(Map.entry(memory, similarity));
            }

            scored.sort(Comparator.comparingDouble(Map.Entry<LongTermMemory, Double>::getValue).reversed());

            return scored.stream()
                    .limit(topK)
                    .map(entry -> entry.getKey().getContent())
                    .collect(Collectors.toList());

        } catch (Exception e) {
            log.warn("Vector retrieval failed, falling back to latest memories", e);
            return retrieveLatestMemories(userId, topK);
        }
    }

    private List<String> retrieveLatestMemories(Integer userId, int topK) {
        try {
            Query queryObj = new Query(Criteria.where("userId").is(userId));
            queryObj.limit(topK);
            List<LongTermMemory> memories = mongoTemplate.find(queryObj, LongTermMemory.class);
            return memories.stream()
                    .map(LongTermMemory::getContent)
                    .collect(Collectors.toList());
        } catch (Exception e) {
            log.error("Fallback retrieval also failed", e);
            return new ArrayList<>();
        }
    }

    @Override
    public void storeLongTermMemory(Integer userId, String content, String metadata) {
        LongTermMemory memory = new LongTermMemory();
        memory.setUserId(userId);
        memory.setContent(content);
        memory.setMetadata(metadata);
        memory.setCreatedAt(LocalDateTime.now());

        try {
            float[] vector = llmClient.embed(content);
            memory.setVector(VectorMath.toList(vector));
            log.debug("Stored long-term memory with vector (dim={})", vector.length);
        } catch (Exception e) {
            log.warn("Failed to generate embedding, storing without vector", e);
        }

        mongoTemplate.save(memory);

        try {
            String sessionId = extractSessionIdFromMetadata(metadata, userId);
            ParsedSession parsed = parseSession(sessionId);
            String conversationId = parsed.conversationId;
            memorySyncMapper.insertRecord(
                    userId,
                    sessionId,
                    conversationId,
                    "LONG_TERM",
                    LocalDateTime.now()
            );
        } catch (Exception e) {
            log.warn("Write LONG_TERM memory_sync failed: {}", e.getMessage());
        }
    }

    @Override
    public List<String> getEntityMemory(Integer userId) {
        String key = ENTITY_PREFIX + userId;
        Map<Object, Object> entities = redisTemplate.opsForHash().entries(key);
        List<String> results = new ArrayList<>();
        for (Map.Entry<Object, Object> entry : entities.entrySet()) {
            results.add(entry.getKey() + ": " + entry.getValue());
        }
        return results;
    }

    @Override
    public void storeEntityMemory(Integer userId, String key, String value) {
        String hashKey = ENTITY_PREFIX + userId;
        redisTemplate.opsForHash().put(hashKey, key, value);
    }

    private String extractSessionIdFromMetadata(String metadata, Integer userId) {
        if (metadata != null && !metadata.isBlank()) {
            Matcher m = SESSION_ID_IN_META.matcher(metadata);
            if (m.find()) {
                return m.group(1);
            }
            for (String part : metadata.split("[,&\\s]")) {
                if (part.contains("_") && part.matches("\\d+_.+")) {
                    return part;
                }
            }
        }
        String uid = (userId == null) ? "0" : String.valueOf(userId);
        return uid + "_default";
    }

    private static class ParsedSession {
        final Integer userId;
        final String conversationId;

        ParsedSession(Integer userId, String conversationId) {
            this.userId = userId;
            this.conversationId = conversationId;
        }
    }

    private ParsedSession parseSession(String sessionId) {
        if (sessionId == null) {
            return new ParsedSession(0, "default");
        }
        Matcher m = SESSION_ID_PATTERN.matcher(sessionId);
        if (m.matches()) {
            try {
                Integer uid = Integer.parseInt(m.group(1));
                String cid = m.group(2);
                return new ParsedSession(uid, cid);
            } catch (NumberFormatException ignore) {
            }
        }
        return new ParsedSession(0, sessionId != null ? sessionId : "default");
    }
}
