package com.qcby.agent.planner;

import com.qcby.agent.dto.TaskPlan;

public interface Planner {
    TaskPlan plan(String goal);
    
    TaskPlan.Step getNextStep(TaskPlan plan);
    
    void updateStepResult(TaskPlan plan, Integer stepIndex, String result);
    
    boolean isPlanComplete(TaskPlan plan);
}
