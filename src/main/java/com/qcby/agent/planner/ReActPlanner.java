package com.qcby.agent.planner;

import com.qcby.agent.dto.TaskPlan;
import com.qcby.agent.dto.TaskPlan.Step;
import com.qcby.agent.llm.LlmClient;
import com.qcby.agent.llm.PromptTemplateManager;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Component
public class ReActPlanner implements Planner {

    @Autowired
    private LlmClient llmClient;

    @Autowired
    private PromptTemplateManager promptTemplateManager;

    @Override
    public TaskPlan plan(String goal) {
        TaskPlan plan = new TaskPlan();
        plan.setPlanId(UUID.randomUUID().toString());
        plan.setGoal(goal);
        plan.setSteps(new ArrayList<>());

        String prompt = promptTemplateManager.renderTemplate("react", Map.of(
                "task", goal,
                "history", "",
                "tools", "",
                "longTermMemory", "",
                "observations", ""
        ));

        try {
            String response = llmClient.chat(null, null, prompt);
            List<Step> steps = parseSteps(response);
            plan.setSteps(steps);
        } catch (Exception e) {
            log.warn("Failed to generate plan using LLM, creating default plan", e);
            Step step = new Step();
            step.setIndex(1);
            step.setThought("直接回答用户问题");
            step.setAction("finish");
            plan.getSteps().add(step);
        }

        return plan;
    }

    @Override
    public Step getNextStep(TaskPlan plan) {
        for (Step step : plan.getSteps()) {
            if (!Boolean.TRUE.equals(step.getCompleted())) {
                return step;
            }
        }
        return null;
    }

    @Override
    public void updateStepResult(TaskPlan plan, Integer stepIndex, String result) {
        for (Step step : plan.getSteps()) {
            if (step.getIndex().equals(stepIndex)) {
                step.setActualResult(result);
                step.setCompleted(true);
                break;
            }
        }
    }

    @Override
    public boolean isPlanComplete(TaskPlan plan) {
        return plan.getSteps().stream().allMatch(s -> Boolean.TRUE.equals(s.getCompleted()));
    }

    public List<Step> parseSteps(String response) {
        List<Step> steps = new ArrayList<>();
        String[] lines = response.split("\n");
        
        Step currentStep = null;
        int stepIndex = 1;
        
        for (String line : lines) {
            line = line.trim();
            if (line.startsWith("Thought:")) {
                if (currentStep != null) {
                    steps.add(currentStep);
                }
                currentStep = new Step();
                currentStep.setIndex(stepIndex++);
                currentStep.setThought(line.substring("Thought:".length()).trim());
            } else if (line.startsWith("Action:") && currentStep != null) {
                currentStep.setAction(line.substring("Action:".length()).trim());
            } else if (line.startsWith("Action Input:") && currentStep != null) {
                currentStep.setToolArgs(line.substring("Action Input:".length()).trim());
            }
        }
        
        if (currentStep != null) {
            steps.add(currentStep);
        }
        
        return steps;
    }
}
