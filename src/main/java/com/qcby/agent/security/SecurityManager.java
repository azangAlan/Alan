package com.qcby.agent.security;

public interface SecurityManager {
    boolean checkContent(String content);
    
    boolean checkToolPermission(String userId, String toolName);
    
    boolean checkRateLimit(String userId);
    
    boolean checkPromptInjection(String prompt);
}
