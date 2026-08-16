package com.qcby.agent.dto;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class ChatResponse {
    private String content;
    private String sessionId;
    private String conversationId;
    private Integer round;
    private List<ToolUsage> toolsUsed;
    private Long tokenCount;
    private String modelTag;

    @Data
    public static class ToolUsage {
        private String toolName;
        private String input;
        private String output;
    }
}
