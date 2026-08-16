package com.qcby.agent.entity;

import lombok.Data;
import java.time.LocalDateTime;

@Data
public class MemorySync {
    private Long id;
    private Integer userId;
    private String sessionId;
    private String conversationId;
    private String memoryType;
    private LocalDateTime createdAt;
}
