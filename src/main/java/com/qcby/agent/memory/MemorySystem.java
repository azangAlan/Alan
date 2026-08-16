package com.qcby.agent.memory;

import java.util.List;

public interface MemorySystem {
    List<String> getShortTermMemory(String sessionId);
    
    void addShortTermMemory(String sessionId, String role, String content);
    
    void clearShortTermMemory(String sessionId);
    
    void clearAllMemory(Integer userId, String conversationId);
    
    List<String> retrieveLongTermMemory(Integer userId, String query, int topK);
    
    void storeLongTermMemory(Integer userId, String content, String metadata);
    
    List<String> getEntityMemory(Integer userId);
    
    void storeEntityMemory(Integer userId, String key, String value);
}
