package com.qcby.agent.rag;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 文本分割器（Text Splitter）
 * 
 * 作用：
 *   将长文档切分为小块（chunk），每个chunk独立向量化
 *   chunk 不能太长（超过模型token限制），也不能太短（丢失上下文）
 *   相邻 chunk 之间保留重叠（overlap），保证语义连续性
 * 
 * 参数说明：
 *   chunkSize: 每个块的最大字符数（默认500）
 *   overlap: 相邻块的重叠字符数（默认100）
 * 
 * 分割策略：
 *   1. 优先按段落分割（\n\n）
 *   2. 段落过长时按句子分割（。！？.!?）
 *   3. 句子过长时按字符数硬切分
 */
@Slf4j
@Component
public class TextSplitter {

    private final int chunkSize;
    private final int overlap;

    public TextSplitter() {
        this.chunkSize = 500;
        this.overlap = 100;
    }

    /**
     * 将长文本分割为多个chunk
     * 
     * @param text 原始文本
     * @return chunk列表
     */
    public List<String> split(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        text = text.trim();
        
        List<String> chunks = new ArrayList<>();
        
        // 1. 先按段落分割
        String[] paragraphs = text.split("\n\n+");
        List<String> sentences = new ArrayList<>();
        for (String para : paragraphs) {
            para = para.trim();
            if (para.isEmpty()) continue;
            
            if (para.length() <= chunkSize) {
                sentences.add(para);
            } else {
                // 2. 段落过长，按句子分割
                splitBySentence(para, sentences);
            }
        }
        
        // 3. 将句子合并为指定大小的chunk，保留overlap
        StringBuilder currentChunk = new StringBuilder();
        for (String sentence : sentences) {
            if (currentChunk.length() + sentence.length() + 1 > chunkSize && currentChunk.length() > 0) {
                chunks.add(currentChunk.toString().trim());
                // 保留overlap：取当前chunk末尾的overlap个字符
                String chunkText = currentChunk.toString();
                int overlapStart = Math.max(0, chunkText.length() - overlap);
                currentChunk = new StringBuilder(chunkText.substring(overlapStart));
            }
            currentChunk.append(sentence).append("\n");
        }
        if (currentChunk.length() > 0) {
            chunks.add(currentChunk.toString().trim());
        }
        
        log.info("Text split: {} chars -> {} chunks", text.length(), chunks.size());
        return chunks;
    }

    /**
     * 按句子分割过长的段落
     */
    private void splitBySentence(String paragraph, List<String> sentences) {
        // 匹配中英文句子结束符
        String[] parts = paragraph.split("(?<=[。！？.!?])\\s*");
        for (String part : parts) {
            part = part.trim();
            if (part.isEmpty()) continue;
            
            if (part.length() <= chunkSize) {
                sentences.add(part);
            } else {
                // 3. 句子过长，按字符数硬切分
                for (int i = 0; i < part.length(); i += chunkSize) {
                    int end = Math.min(part.length(), i + chunkSize);
                    sentences.add(part.substring(i, end));
                }
            }
        }
    }
}
