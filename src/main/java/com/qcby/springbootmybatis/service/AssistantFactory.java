package com.qcby.springbootmybatis.service;

import dev.langchain4j.community.model.dashscope.QwenChatModel;
import dev.langchain4j.community.model.dashscope.QwenStreamingChatModel;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.openai.OpenAiChatModel;
import dev.langchain4j.model.openai.OpenAiStreamingChatModel;
import dev.langchain4j.memory.chat.ChatMemoryProvider;
import dev.langchain4j.service.AiServices;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 多模型工厂：根据前端传入的模型名，动态构建并缓存对应的 Assistant 实例。
 * 支持：
 *   - DeepSeek（OpenAI 兼容协议，deepseek-chat）
 *   - 阿里云百炼 / 通义千问（qwen-plus / qwen-max / qwen-turbo ...）
 * 记忆（chatMemoryProvider）在所有模型间共享，切换模型可无缝继续同一段对话。
 */
@Component
public class AssistantFactory {

    @Autowired
    private ChatMemoryProvider chatMemoryProvider;

    @Value("${app.llm.deepseek.api-key:${DEEPSEEK_API_KEY:}}")
    private String deepseekApiKey;
    @Value("${app.llm.deepseek.model-name:deepseek-chat}")
    private String deepseekModelName;
    @Value("${app.llm.deepseek.base-url:https://api.deepseek.com/v1}")
    private String deepseekBaseUrl;

    @Value("${app.llm.dashscope.api-key:${DASHSCOPE_API_KEY:}}")
    private String dashscopeApiKey;

    // 每个模型名 -> 对应的 Assistant 实例（懒加载 + 缓存，避免重复构建）
    private final Map<String, Assistant> assistantCache = new ConcurrentHashMap<>();

    private static final String DEFAULT_MODEL = "deepseek-chat";

    public Assistant getAssistant(String model) {
        if (model == null || model.isBlank()) {
            model = DEFAULT_MODEL;
        }
        return assistantCache.computeIfAbsent(model, this::buildAssistant);
    }

    private StreamingChatModel buildStreamingChatModel(String model) {
        if (model != null && model.startsWith("qwen")) {
            return QwenStreamingChatModel.builder().apiKey(dashscopeApiKey).modelName(model).build();
        }
        return OpenAiStreamingChatModel.builder()
                .apiKey(deepseekApiKey).modelName(model != null ? model : "deepseek-chat")
                .baseUrl(deepseekBaseUrl).build();
    }

    private Assistant buildAssistant(String model) {
        ChatModel chatModel = buildChatModel(model);
        return AiServices.builder(Assistant.class)
                .chatModel(chatModel)
                .chatMemoryProvider(chatMemoryProvider)
                .streamingChatModel(buildStreamingChatModel(model))
                .build();
    }

    private ChatModel buildChatModel(String model) {
        // 阿里云百炼（通义千问）系列：以 qwen 开头
        if (model != null && model.startsWith("qwen")) {
            return QwenChatModel.builder()
                    .apiKey(dashscopeApiKey)
                    .modelName(model)
                    .build();
        }
        // 默认 / deepseek：走 OpenAI 兼容协议
        if (model == null || model.isBlank() || "deepseek-chat".equals(model)) {
            return OpenAiChatModel.builder()
                    .apiKey(deepseekApiKey)
                    .modelName(deepseekModelName)
                    .baseUrl(deepseekBaseUrl)
                    .logRequests(true)
                    .logResponses(true)
                    .build();
        }
        // 其他未知模型也走 OpenAI 兼容配置（可改 base-url 指向别家）
        return OpenAiChatModel.builder()
                .apiKey(deepseekApiKey)
                .modelName(model)
                .baseUrl(deepseekBaseUrl)
                .build();

    }
}
    