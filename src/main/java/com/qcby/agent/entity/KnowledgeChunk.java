package com.qcby.agent.entity;

import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;
import java.util.List;

/**
 * RAG 知识库文档块实体
 * 
 * 知识库构建流程：
 * 1. 用户上传文档（TXT/Markdown/纯文本）
 * 2. TextSplitter 将文档切分为小块（chunk）
 * 3. 对每个 chunk 调用 Embedding API 生成向量
 * 4. 将 chunk 文本 + 向量存入 MongoDB
 * 
 * 检索流程：
 * 1. 用户提问 → 将问题向量化
 * 2. 在 MongoDB 中计算余弦相似度
 * 3. 返回 topK 最相关的 chunk
 * 4. 将 chunk 内容拼接进 Prompt 发给 LLM
 */
@Data
@Document(collection = "knowledge_chunk")
public class KnowledgeChunk {
    @Id
    private String id;
    
    /** 所属文档名称（如 "产品手册.txt"） */
    private String documentName;
    
    /** 块在原文中的序号（第几个chunk） */
    private Integer chunkIndex;
    
    /** 块的文本内容 */
    private String content;
    
    /** 文本的向量表示（1024维） */
    private List<Float> vector;
    
    /** 块的字符长度 */
    private Integer length;
    
    /** 创建时间 */
    private LocalDateTime createdAt;
}
