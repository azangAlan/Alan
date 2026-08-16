package com.qcby.agent.llm;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;

public interface LlmClient {
    String chat(String model, String memoryId, String prompt);
    
    void chatStreaming(String model, String memoryId, String prompt, 
                       java.util.function.Consumer<String> tokenCallback,
                       Runnable onComplete,
                       java.util.function.Consumer<Throwable> onError);
    
    StreamingChatModel getStreamingModel(String model);
    
    ChatModel getModel(String model);
    
    /**
     * 将文本转换为向量（Embedding）
     * @param text 待向量化的文本
     * @return 向量数组（如 1536 维浮点数组）
     */
    float[] embed(String text);
}
