package com.qcby.springbootmybatis.dto;
//对应前端发来的 {message, userId}

import lombok.Data;

@Data
public class ChatRequest {
    private String message;
    private Integer userId;
    private String conversationId; // 会话ID，同一用户可创建多个对话；为空时默认 "default"
    private String model;           // 模型标识，如 deepseek-chat / qwen-plus；为空时用默认模型
}
