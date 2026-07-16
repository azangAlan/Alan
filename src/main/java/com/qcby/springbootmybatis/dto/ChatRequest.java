package com.qcby.springbootmybatis.dto;
//对应前端发来的 {message, userId}

import lombok.Data;

@Data
public class ChatRequest {
    private String message;
    private Integer userId;
}
