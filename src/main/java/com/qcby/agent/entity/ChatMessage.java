package com.qcby.agent.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class ChatMessage {
    private Long id;
    private String sessionId;
    private String role;
    private String content;
    private String toolName;
    private String toolResult;
    private Integer round;
    private LocalDateTime createdAt;
}
