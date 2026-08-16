package com.qcby.agent.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class UserEntity {
    private Integer id;
    private String username;
    private String password;
    private String role;
    private String guestSessionId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
