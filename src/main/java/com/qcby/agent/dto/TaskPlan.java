package com.qcby.agent.dto;

import lombok.Data;

import java.util.List;

@Data
public class TaskPlan {
    private String planId;
    private String goal;
    private List<Step> steps;

    @Data
    public static class Step {
        private Integer index;
        private String thought;
        private String action;
        private String toolName;
        private String toolArgs;
        private String expectedResult;
        private String actualResult;
        private Boolean completed;
    }
}
