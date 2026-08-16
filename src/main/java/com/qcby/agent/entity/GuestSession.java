package com.qcby.agent.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class GuestSession {
    private String id;
    private LocalDateTime createdAt;
    private LocalDateTime expiresAt;
    private Integer userId;
    private String lastIp;
}
