package com.qcby.agent.entity;

import com.qcby.agent.enums.AgentStatus;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class AgentSession {
    private Long id;
    private String sessionId;
    private Integer userId;
    private String conversationId;
    private String model;
    private AgentStatus status;
    private Integer currentIteration;
    private String taskGoal;
    private String intermediateResult;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
