package com.qcby.agent.reflection;

public interface Reflector {
    String reflect(String goal, String executionHistory, String result, String error);
    
    void storeReflection(String sessionId, String reflection);
}
