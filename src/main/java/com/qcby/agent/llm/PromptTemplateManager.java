package com.qcby.agent.llm;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class PromptTemplateManager {

    private final Map<String, String> templates = new ConcurrentHashMap<>();

    public PromptTemplateManager() {
        templates.put("react", """
            You are an AI Agent. Use the following format:
            
            Thought: [Your reasoning about what to do next]
            Action: [tool_name]
            Action Input: [JSON parameters]
            
            Available tools:
            {tools}
            
            Current task: {task}
            
            Conversation history:
            {history}
            
            Long term memory:
            {longTermMemory}
            
            Previous observations:
            {observations}
            
            If you have enough information to answer the user directly without calling a tool, use:
            Thought: I have enough information to answer.
            Action: finish
            Action Input: {"summary": "[Your final answer]"}
            """);

        templates.put("summary", """
            Summarize the following conversation into key facts that should be remembered for future conversations.
            Focus on extracting user preferences, important facts, and conclusions.
            
            Conversation:
            {conversation}
            
            Key facts to remember (JSON format):
            """);

        templates.put("reflection", """
            你是一个具有反思能力的 Agent。请分析以下任务执行过程，找出问题所在。

            任务目标: {goal}
            执行历史: {history}
            最终结果: {result}
            错误信息(如有): {error}

            请分析:
            1. 犯了什么错误？
            2. 缺少了什么信息？
            3. 下次应该怎么做才能避免这个问题？

            反思结果（JSON 格式）:
            """);
    }

    public String getTemplate(String name) {
        return templates.getOrDefault(name, "");
    }

    public String renderTemplate(String name, Map<String, Object> variables) {
        String template = getTemplate(name);
        if (template.isEmpty()) {
            return "";
        }
        for (Map.Entry<String, Object> entry : variables.entrySet()) {
            template = template.replace("{" + entry.getKey() + "}", 
                    entry.getValue() != null ? entry.getValue().toString() : "");
        }
        return template;
    }

    public void registerTemplate(String name, String template) {
        templates.put(name, template);
    }
}
