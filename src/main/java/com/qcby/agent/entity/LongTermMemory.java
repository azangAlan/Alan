package com.qcby.agent.entity;

import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 长期记忆实体（存储在 MongoDB 中）
 * 
 * 字段说明：
 * - id: MongoDB 自动生成的文档ID
 * - userId: 用户ID，用于隔离不同用户的记忆
 * - content: 记忆内容文本
 * - vector: 文本的向量表示（1024维浮点数组），用于语义相似度检索
 * - metadata: 附加元数据（如来源、时间等）
 * - relevanceScore: 相关度评分（检索时计算）
 * - createdAt: 创建时间
 */
@Data
@Document(collection = "long_term_memory")
public class LongTermMemory {
    @Id
    private String id;
    private Integer userId;
    private String content;
    
    /**
     * 向量字段：存储文本的 Embedding 向量
     * Qwen text-embedding-v3 返回 1024 维向量
     * MongoDB 原生支持 List<Float> 存储
     */
    private List<Float> vector;
    
    private String metadata;
    private Double relevanceScore;
    private LocalDateTime createdAt;
}
