package com.qcby.springbootmybatis.service;


import dev.langchain4j.service.MemoryId;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.spring.AiService;

import static dev.langchain4j.service.spring.AiServiceWiringMode.EXPLICIT;

@AiService(
        wiringMode = EXPLICIT,
        chatModel = "qwenChatModel",
        chatMemoryProvider = "chatMemoryProvider"
)
public interface Assistant {
    //有记忆对话，多轮对话
    String chat(@MemoryId int memoryId, @UserMessage String userMessage);

    //无记忆对话，一次性任务
    String chatNoMemory( @UserMessage String userMessage);
}
