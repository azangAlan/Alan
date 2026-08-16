package com.qcby.agent.reflection;

import com.qcby.agent.llm.LlmClient;
import com.qcby.agent.llm.PromptTemplateManager;
import com.qcby.agent.memory.MemorySystem;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Map;

@Slf4j
@Component
public class ReflectorImpl implements Reflector {

    @Autowired
    private LlmClient llmClient;

    @Autowired
    private PromptTemplateManager promptTemplateManager;

    @Autowired
    private MemorySystem memorySystem;

    @Override
    public String reflect(String goal, String executionHistory, String result, String error) {
        String prompt = promptTemplateManager.renderTemplate("reflection", Map.of(
                "goal", goal,
                "history", executionHistory,
                "result", result,
                "error", error != null ? error : ""
        ));

        try {
            return llmClient.chat(null, null, prompt);
        } catch (Exception e) {
            log.error("Reflection failed", e);
            return "反思失败: " + e.getMessage();
        }
    }

    @Override
    public void storeReflection(String sessionId, String reflection) {
        memorySystem.addShortTermMemory(sessionId, "反思", reflection);
    }
}
