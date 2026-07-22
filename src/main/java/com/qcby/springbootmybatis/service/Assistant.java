package com.qcby.springbootmybatis.service;


import dev.langchain4j.service.MemoryId;
import dev.langchain4j.service.TokenStream;
import dev.langchain4j.service.UserMessage;

// 纯接口，由 AssistantFactory 通过 AiServices.builder 手动构建（支持多模型动态切换）


public interface Assistant {
    //有记忆对话，多轮对话（memoryId 为复合键：userId_conversationId）
    String chat(@MemoryId String memoryId, @UserMessage String userMessage);

    //无记忆对话，一次性任务
    String chatNoMemory( @UserMessage String userMessage);

    //SSE流式输出
    TokenStream stream(@MemoryId String memoryId, @UserMessage String userMessage);
}
