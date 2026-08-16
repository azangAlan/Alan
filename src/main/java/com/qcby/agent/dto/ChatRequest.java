package com.qcby.agent.dto;

import lombok.Data;
import java.util.List;

@Data
public class ChatRequest {
    private String message;
    private Integer userId;
    private String conversationId;
    private String model;
    private Boolean enableLongTermMemory;
    /** 用户上传的附件（图片/文档） */
    private List<Attachment> attachments;
}
