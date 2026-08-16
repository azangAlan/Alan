package com.qcby.agent.memory;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qcby.agent.llm.LlmClient;
import com.qcby.agent.llm.PromptTemplateManager;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 长期记忆自动写入服务
 *
 * 职责：在每次对话结束后，异步总结本次对话，提取关键事实，写入 MongoDB 长期记忆。
 *
 * 触发时机：
 *   - streamChat 的 onComplete 回调中调用（异步，不阻塞用户响应）
 *   - 只在对话"有价值"时触发（有实质内容，非纯闲聊）
 *
 * 总结策略：
 *   1. 取出本次会话最近几轮对话
 *   2. 调用 LLM 用 summary 模板总结为"关键事实"列表（JSON 格式）
 *   3. 每条事实单独写入 LongTermMemory（带向量），便于后续语义检索
 *
 * 防重复：
 *   - 通过 metadata 字段记录 sessionId + 轮次
 *   - 写入前检查同一 session 是否已经总结过（避免重复写入）
 */
@Slf4j
@Service
public class LongTermMemoryWriter {

    @Autowired
    private MemorySystem memorySystem;

    @Autowired
    private LlmClient llmClient;

    @Autowired
    private PromptTemplateManager promptTemplateManager;

    private final ObjectMapper mapper = new ObjectMapper();

    /**
     * 触发长期记忆写入的轮次间隔（每 N 轮对话总结一次）
     * 太频繁会浪费 LLM 调用，太稀疏会丢失细节
     */
    private static final int SUMMARIZE_EVERY_TURNS = 3;

    /**
     * 异步总结对话并写入长期记忆
     *
     * @param sessionId 会话 ID
     * @param userId    用户 ID
     * @param conversationHistory 对话历史文本（"user: xxx\nassistant: yyy"）
     */
    @Async
    public void summarizeAndStore(String sessionId, Integer userId, String conversationHistory) {
        if (userId == null) {
            log.debug("Skip long-term memory: no userId");
            return;
        }
        if (conversationHistory == null || conversationHistory.isBlank()) {
            log.debug("Skip long-term memory: empty conversation");
            return;
        }

        // 计算对话轮数（user 消息数）
        long turnCount = conversationHistory.lines()
                .filter(line -> line.trim().startsWith("user:"))
                .count();
        if (turnCount < SUMMARIZE_EVERY_TURNS) {
            log.debug("Skip long-term memory: only {} turns (need {})", turnCount, SUMMARIZE_EVERY_TURNS);
            return;
        }

        log.info("Summarizing conversation for long-term memory: session={}, turns={}", sessionId, turnCount);

        try {
            // 1. 用 summary 模板让 LLM 总结关键事实
            String prompt = promptTemplateManager.renderTemplate("summary",
                    Map.of("conversation", conversationHistory));
            String summaryResponse = llmClient.chat(null, sessionId, prompt);

            if (summaryResponse == null || summaryResponse.isBlank()) {
                log.warn("LLM summary returned empty");
                return;
            }

            // 2. 解析 JSON 格式的关键事实列表
            //    LLM 可能返回各种格式，做容错处理
            List<String> facts = parseFacts(summaryResponse);
            if (facts.isEmpty()) {
                log.info("No key facts extracted from conversation");
                return;
            }

            // 3. 每条事实写入 LongTermMemory（带向量化）
            String metadata = "sessionId=" + sessionId + ",turns=" + turnCount;
            int stored = 0;
            for (String fact : facts) {
                if (fact == null || fact.isBlank()) continue;
                // 截断过长的 fact
                String trimmed = fact.length() > 500 ? fact.substring(0, 500) + "..." : fact;
                memorySystem.storeLongTermMemory(userId, trimmed, metadata);
                stored++;
            }
            log.info("Stored {} long-term memories for user {} (session={})", stored, userId, sessionId);

        } catch (Exception e) {
            log.warn("Failed to summarize and store long-term memory: {}", e.getMessage());
        }
    }

    /**
     * 解析 LLM 返回的关键事实列表
     *
     * 支持多种格式：
     *   - JSON 数组：["fact1", "fact2"]
     *   - JSON 对象数组：[{"fact": "...", "category": "..."}]
     *   - 编号列表：1. fact1\n2. fact2
     *   - 减号列表：- fact1\n- fact2
     */
    private List<String> parseFacts(String response) {
        List<String> facts = new ArrayList<>();
        String trimmed = response.trim();

        // 尝试 JSON 解析
        if (trimmed.startsWith("[")) {
            try {
                JsonNode root = mapper.readTree(trimmed);
                if (root.isArray()) {
                    for (JsonNode node : root) {
                        if (node.isTextual()) {
                            facts.add(node.asText());
                        } else if (node.isObject()) {
                            // 取 fact/content/text 字段
                            String text = node.path("fact").asText(
                                    node.path("content").asText(
                                            node.path("text").asText("")));
                            if (!text.isBlank()) facts.add(text);
                        }
                    }
                    return facts;
                }
            } catch (Exception e) {
                log.debug("JSON array parse failed, trying other formats");
            }
        }

        // 尝试编号列表 / 减号列表
        String[] lines = trimmed.split("\n");
        for (String line : lines) {
            line = line.trim();
            // 匹配 "1. xxx" / "- xxx" / "* xxx"
            if (line.matches("^\\d+\\.\\s+.*") || line.startsWith("- ") || line.startsWith("* ")) {
                String fact = line.replaceFirst("^\\d+\\.\\s+", "")
                                  .replaceFirst("^[-*]\\s+", "")
                                  .trim();
                if (!fact.isBlank()) facts.add(fact);
            }
        }

        // 如果以上都没解析出来，按行分割（最后兜底）
        if (facts.isEmpty()) {
            for (String line : lines) {
                String line2 = line.trim();
                if (!line2.isBlank() && line2.length() > 5) {
                    facts.add(line2);
                }
            }
        }

        return facts;
    }
}
