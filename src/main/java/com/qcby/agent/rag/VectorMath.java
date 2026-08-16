package com.qcby.agent.rag;

import java.util.List;

/**
 * 向量数学工具类
 * 
 * 核心算法：余弦相似度（Cosine Similarity）
 * 
 * 原理：
 *   将两个向量看作高维空间中的方向，
 *   通过计算它们之间的夹角余弦值来衡量相似度。
 *   值域 [-1, 1]，值越大表示越相似。
 * 
 * 公式：
 *   similarity = (A · B) / (||A|| × ||B||)
 *   其中 A·B 是点积，||A|| 是向量模长
 */
public class VectorMath {

    /**
     * 计算两个向量的余弦相似度
     * 
     * @param a 向量A（如用户问题的Embedding）
     * @param b 向量B（如知识库chunk的Embedding）
     * @return 相似度分数 [0, 1]，越接近1越相似
     */
    public static double cosineSimilarity(float[] a, float[] b) {
        if (a == null || b == null || a.length == 0 || b.length == 0) {
            return 0.0;
        }
        if (a.length != b.length) {
            return 0.0;
        }
        
        double dotProduct = 0.0;   // 点积 A·B
        double normA = 0.0;       // ||A||²
        double normB = 0.0;       // ||B||²
        for (int i = 0; i < a.length; i++) {
            dotProduct += a[i] * b[i];
            normA += a[i] * a[i];
            normB += b[i] * b[i];
        }
        
        if (normA == 0 || normB == 0) {
            return 0.0;
        }
        
        return dotProduct / (Math.sqrt(normA) * Math.sqrt(normB));
    }

    /**
     * 计算两个向量的余弦相似度（List<Float> 版本）
     * MongoDB 中向量以 List<Float> 存储
     */
    public static double cosineSimilarity(List<Float> a, List<Float> b) {
        if (a == null || b == null || a.isEmpty() || b.isEmpty()) {
            return 0.0;
        }
        if (a.size() != b.size()) {
            return 0.0;
        }
        
        double dotProduct = 0.0;
        double normA = 0.0;
        double normB = 0.0;
        for (int i = 0; i < a.size(); i++) {
            float va = a.get(i);
            float vb = b.get(i);
            dotProduct += va * vb;
            normA += va * va;
            normB += vb * vb;
        }
        
        if (normA == 0 || normB == 0) {
            return 0.0;
        }
        
        return dotProduct / (Math.sqrt(normA) * Math.sqrt(normB));
    }

    /**
     * 计算两个向量的余弦相似度（混合类型版本）
     * 查询向量通常是 float[]（来自 Embedding API）
     * 存储向量是 List<Float>（来自 MongoDB）
     */
    public static double cosineSimilarity(float[] a, List<Float> b) {
        if (a == null || b == null || a.length == 0 || b.isEmpty()) {
            return 0.0;
        }
        if (a.length != b.size()) {
            return 0.0;
        }
        
        double dotProduct = 0.0;
        double normA = 0.0;
        double normB = 0.0;
        for (int i = 0; i < a.length; i++) {
            float va = a[i];
            float vb = b.get(i);
            dotProduct += va * vb;
            normA += va * va;
            normB += vb * vb;
        }
        
        if (normA == 0 || normB == 0) {
            return 0.0;
        }
        
        return dotProduct / (Math.sqrt(normA) * Math.sqrt(normB));
    }

    /**
     * 将 float[] 转为 List<Float>（用于存入 MongoDB）
     */
    public static List<Float> toList(float[] arr) {
        if (arr == null) return List.of();
        List<Float> list = new java.util.ArrayList<>(arr.length);
        for (float v : arr) {
            list.add(v);
        }
        return list;
    }

    /**
     * 将 List<Float> 转为 float[]（用于计算）
     */
    public static float[] toArray(List<Float> list) {
        if (list == null || list.isEmpty()) return new float[0];
        float[] arr = new float[list.size()];
        for (int i = 0; i < list.size(); i++) {
            arr[i] = list.get(i);
        }
        return arr;
    }
}
