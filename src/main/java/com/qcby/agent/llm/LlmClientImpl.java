package com.qcby.agent.llm;

import dev.langchain4j.community.model.dashscope.QwenChatModel;
import dev.langchain4j.community.model.dashscope.QwenEmbeddingModel;
import dev.langchain4j.community.model.dashscope.QwenStreamingChatModel;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import dev.langchain4j.model.openai.OpenAiChatModel;
import dev.langchain4j.model.openai.OpenAiStreamingChatModel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Component
public class LlmClientImpl implements LlmClient {

    @Value("${app.llm.deepseek.api-key:}")
    private String deepseekApiKey;

    @Value("${app.llm.deepseek.model-name:deepseek-chat}")
    private String deepseekModelName;

    @Value("${app.llm.deepseek.base-url:https://api.deepseek.com/v1}")
    private String deepseekBaseUrl;

    @Value("${app.llm.deepseek.timeout:60000}")
    private Integer timeout;

    @Value("${app.llm.dashscope.api-key:}")
    private String dashscopeApiKey;

    @Value("${app.llm.default-model:qwen-turbo}")
    private String defaultModel;

    @Value("${app.llm.dashscope.embedding-model:text-embedding-v3}")
    private String embeddingModelName;

    private final Map<String, ChatModel> modelCache = new ConcurrentHashMap<>();
    private final Map<String, StreamingChatModel> streamingModelCache = new ConcurrentHashMap<>();
    private volatile QwenEmbeddingModel embeddingModel;

    @Override
    public String chat(String model, String memoryId, String prompt) {
        ChatModel chatModel = getModel(model);
        return chatModel.chat(prompt);
    }

    @Override
    public void chatStreaming(String model, String memoryId, String prompt, 
                              java.util.function.Consumer<String> tokenCallback,
                              Runnable onComplete,
                              java.util.function.Consumer<Throwable> onError) {
        String effectiveModel = (model == null || model.isBlank()) ? defaultModel : model;
        String provider = effectiveModel.startsWith("qwen") ? "DashScope" : "DeepSeek";
        log.info("chatStreaming: model={}, provider={}, memoryId={}", effectiveModel, provider, memoryId);
        StreamingChatModel streamingModel = getStreamingModel(model);
        
        streamingModel.chat(prompt, new StreamingChatResponseHandler() {
            @Override
            public void onPartialResponse(String partialResponse) {
                tokenCallback.accept(partialResponse);
            }
            
            @Override
            public void onCompleteResponse(ChatResponse completeResponse) {
                log.debug("Streaming chat completed");
                if (onComplete != null) {
                    onComplete.run();
                }
            }
            
            @Override
            public void onError(Throwable error) {
                log.error("Streaming chat error", error);
                if (onError != null) {
                    onError.accept(error);
                }
            }
        });
    }

    @Override
    public StreamingChatModel getStreamingModel(String model) {
        if (model == null || model.isBlank()) {
            model = defaultModel;
        }
        return streamingModelCache.computeIfAbsent(model, this::buildStreamingModel);
    }

    @Override
    public ChatModel getModel(String model) {
        if (model == null || model.isBlank()) {
            model = defaultModel;
        }
        return modelCache.computeIfAbsent(model, this::buildModel);
    }

    /**
     * 调用 Qwen Embedding API 将文本转换为向量
     * 返回的是 1024 维浮点数组（text-embedding-v3 模型）
     */
    @Override
    public float[] embed(String text) {
        if (text == null || text.isBlank()) {
            return new float[0];
        }
        try {
            QwenEmbeddingModel model = getEmbeddingModel();
            TextSegment segment = TextSegment.from(text);
            return model.embed(segment).content().vector();
        } catch (Exception e) {
            log.error("Embedding failed for text: {}", text.substring(0, Math.min(text.length(), 50)), e);
            return new float[0];
        }
    }

    private QwenEmbeddingModel getEmbeddingModel() {
        if (embeddingModel == null) {
            synchronized (this) {
                if (embeddingModel == null) {
                    embeddingModel = QwenEmbeddingModel.builder()
                            .apiKey(dashscopeApiKey)
                            .modelName(embeddingModelName)
                            .build();
                    log.info("Initialized QwenEmbeddingModel: {}", embeddingModelName);
                }
            }
        }
        return embeddingModel;
    }

    private ChatModel buildModel(String model) {
        if (model.startsWith("qwen")) {
            return QwenChatModel.builder()
                    .apiKey(dashscopeApiKey)
                    .modelName(model)
                    .build();
        }
        return OpenAiChatModel.builder()
                .apiKey(deepseekApiKey)
                .modelName(model)
                .baseUrl(deepseekBaseUrl)
                .timeout(Duration.ofMillis(timeout))
                .logRequests(true)
                .logResponses(true)
                .build();
    }

    private StreamingChatModel buildStreamingModel(String model) {
        if (model.startsWith("qwen")) {
            return QwenStreamingChatModel.builder()
                    .apiKey(dashscopeApiKey)
                    .modelName(model)
                    .build();
        }
        return OpenAiStreamingChatModel.builder()
                .apiKey(deepseekApiKey)
                .modelName(model)
                .baseUrl(deepseekBaseUrl)
                .timeout(Duration.ofMillis(timeout))
                .build();
    }
}
