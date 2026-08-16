package com.qcby.agent.dto;

import com.qcby.agent.enums.ToolCategory;
import lombok.Data;

import java.util.List;

@Data
public class ToolDefinition {
    private String name;
    private String description;
    private ToolCategory category;
    private List<ToolParameter> parameters;
    private List<String> requiredRoles;
    private Integer timeoutSeconds;

    @Data
    public static class ToolParameter {
        private String name;
        private String type;
        private String description;
        private Boolean required;
        private Object defaultValue;
    }
}
