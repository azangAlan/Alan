package com.qcby.agent.rag;

import com.qcby.agent.entity.KnowledgeChunk;
import com.qcby.agent.llm.LlmClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/**
 * RAG 检索增强服务（Retrieval-Augmented Generation）
 * 
 * 核心职责：
 *   1. 知识库构建：文档 → 分块 → 向量化 → 存入MongoDB
 *   2. 知识检索：用户问题 → 向量化 → 余弦相似度检索 → 返回topK相关块
 * 
 * 数据流：
 *   【入库】Document → TextSplitter.split() → chunks[] 
 *          → LlmClient.embed(chunk) → vectors[]
 *          → MongoTemplate.save(KnowledgeChunk)
 * 
 *   【检索】Query → LlmClient.embed(query) → queryVector
 *          → MongoTemplate.findAll(KnowledgeChunk)
 *          → VectorMath.cosineSimilarity(queryVector, chunk.vector) 
 *          → 排序取topK
 */
@Slf4j
@Service
public class RagService {

    @Autowired
    private LlmClient llmClient;

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private TextSplitter textSplitter;

    /**
     * 摄入文档到知识库
     * 
     * @param documentName 文档名称
     * @param content 文档内容
     * @return 入库的chunk数量
     */
    public int ingestDocument(String documentName, String content) {
        log.info("Ingesting document: {}, content length: {}", documentName, content.length());
        
        // 1. 删除该文档的旧chunk（避免重复）
        Query deleteQuery = new Query(Criteria.where("documentName").is(documentName));
        mongoTemplate.remove(deleteQuery, KnowledgeChunk.class);
        
        // 2. 文本分块
        List<String> chunks = textSplitter.split(content);
        if (chunks.isEmpty()) {
            log.warn("No chunks generated from document: {}", documentName);
            return 0;
        }
        
        // 3. 逐块向量化并存储
        int successCount = 0;
        for (int i = 0; i < chunks.size(); i++) {
            String chunkText = chunks.get(i);
            try {
                float[] vector = llmClient.embed(chunkText);
                
                KnowledgeChunk chunk = new KnowledgeChunk();
                chunk.setDocumentName(documentName);
                chunk.setChunkIndex(i);
                chunk.setContent(chunkText);
                chunk.setVector(VectorMath.toList(vector));
                chunk.setLength(chunkText.length());
                chunk.setCreatedAt(LocalDateTime.now());
                
                mongoTemplate.save(chunk);
                successCount++;
            } catch (Exception e) {
                log.error("Failed to embed chunk {} of document {}", i, documentName, e);
            }
        }
        
        log.info("Document ingested: {} chunks saved (out of {})", successCount, chunks.size());
        return successCount;
    }

    /**
     * 检索与查询最相关的知识库内容
     * 
     * @param query 用户查询
     * @param topK 返回最相关的K个结果
     * @return 相关的chunk内容列表（按相似度降序）
     */
    public List<RetrievalResult> retrieve(String query, int topK) {
        if (query == null || query.isBlank()) {
            return List.of();
        }
        
        log.info("RAG retrieval: query='{}', topK={}", query.substring(0, Math.min(query.length(), 50)), topK);
        
        // 1. 将查询向量化
        float[] queryVector = llmClient.embed(query);
        if (queryVector.length == 0) {
            log.warn("Query embedding failed, returning empty results");
            return List.of();
        }
        
        // 2. 加载所有chunk（生产环境应按collection过滤或使用向量索引）
        List<KnowledgeChunk> allChunks = mongoTemplate.findAll(KnowledgeChunk.class);
        if (allChunks.isEmpty()) {
            log.info("Knowledge base is empty, no results");
            return List.of();
        }
        
        // 3. 计算每个chunk与查询的余弦相似度
        List<RetrievalResult> results = new ArrayList<>();
        for (KnowledgeChunk chunk : allChunks) {
            if (chunk.getVector() == null || chunk.getVector().isEmpty()) {
                continue;
            }
            double similarity = VectorMath.cosineSimilarity(queryVector, chunk.getVector());
            results.add(new RetrievalResult(chunk, similarity));
        }
        
        // 4. 按相似度降序排序，取topK
        results.sort(Comparator.comparingDouble(RetrievalResult::getScore).reversed());
        List<RetrievalResult> topResults = results.stream()
                .limit(topK)
                .collect(Collectors.toList());
        
        log.info("RAG retrieval complete: {} results (out of {} chunks)", topResults.size(), allChunks.size());
        topResults.forEach(r -> log.debug("  score={:.4f}, doc={}, chunk={}", 
                r.getScore(), r.getChunk().getDocumentName(), r.getChunk().getChunkIndex()));
        
        return topResults;
    }

    /**
     * 列出知识库中的所有文档
     */
    public List<String> listDocuments() {
        List<KnowledgeChunk> all = mongoTemplate.findAll(KnowledgeChunk.class);
        return all.stream()
                .map(KnowledgeChunk::getDocumentName)
                .distinct()
                .collect(Collectors.toList());
    }

    /**
     * 删除指定文档及其所有chunk
     */
    public boolean deleteDocument(String documentName) {
        Query query = new Query(Criteria.where("documentName").is(documentName));
        long deleted = mongoTemplate.remove(query, KnowledgeChunk.class).getDeletedCount();
        log.info("Deleted document '{}': {} chunks removed", documentName, deleted);
        return deleted > 0;
    }

    /**
     * 检查知识库是否为空
     */
    public boolean isKnowledgeBaseEmpty() {
        long count = mongoTemplate.count(new Query(), KnowledgeChunk.class);
        return count == 0;
    }

    /**
     * 检索结果包装类
     */
    public static class RetrievalResult {
        private final KnowledgeChunk chunk;
        private final double score;

        public RetrievalResult(KnowledgeChunk chunk, double score) {
            this.chunk = chunk;
            this.score = score;
        }

        public KnowledgeChunk getChunk() { return chunk; }
        public double getScore() { return score; }
        public String getContent() { return chunk.getContent(); }
        public String getDocumentName() { return chunk.getDocumentName(); }
    }
}
