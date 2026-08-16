package com.qcby.agent.observability;

import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Component
public class AgentTracer {

    private final Map<String, Trace> traces = new ConcurrentHashMap<>();

    public void startTrace(String sessionId) {
        Trace trace = new Trace();
        trace.setSessionId(sessionId);
        trace.setStartTime(LocalDateTime.now());
        traces.put(sessionId, trace);
        log.info("Started trace for session: {}", sessionId);
    }

    public void addEvent(String sessionId, String eventType, String detail) {
        Trace trace = traces.get(sessionId);
        if (trace != null) {
            trace.getEvents().add(new Event(eventType, detail, LocalDateTime.now()));
            log.debug("Event [{}] for session {}: {}", eventType, sessionId, detail);
        }
    }

    public void addToolCall(String sessionId, String toolName, String input, String output, long durationMs) {
        Trace trace = traces.get(sessionId);
        if (trace != null) {
            trace.getToolCalls().add(new ToolCall(toolName, input, output, durationMs));
            log.info("Tool call [{}] for session {} completed in {}ms", toolName, sessionId, durationMs);
        }
    }

    public void addTokenUsage(String sessionId, long promptTokens, long completionTokens) {
        Trace trace = traces.get(sessionId);
        if (trace != null) {
            trace.setTotalPromptTokens(trace.getTotalPromptTokens() + promptTokens);
            trace.setTotalCompletionTokens(trace.getTotalCompletionTokens() + completionTokens);
        }
    }

    public void endTrace(String sessionId, boolean success, String result) {
        Trace trace = traces.get(sessionId);
        if (trace != null) {
            trace.setEndTime(LocalDateTime.now());
            trace.setSuccess(success);
            trace.setResult(result);
            
            long durationMs = Duration.between(trace.getStartTime(), trace.getEndTime()).toMillis();
            log.info("Trace ended for session {}: success={}, duration={}ms, tools={}, tokens={}",
                    sessionId, success, durationMs,
                    trace.getToolCalls().size(),
                    trace.getTotalPromptTokens() + trace.getTotalCompletionTokens());
            
            traces.remove(sessionId);
        }
    }

    @Data
    public static class Trace {
        private String sessionId;
        private LocalDateTime startTime;
        private LocalDateTime endTime;
        private boolean success;
        private String result;
        private List<Event> events = new ArrayList<>();
        private List<ToolCall> toolCalls = new ArrayList<>();
        private long totalPromptTokens;
        private long totalCompletionTokens;
    }

    @Data
    public static class Event {
        private String eventType;
        private String detail;
        private LocalDateTime timestamp;

        public Event(String eventType, String detail, LocalDateTime timestamp) {
            this.eventType = eventType;
            this.detail = detail;
            this.timestamp = timestamp;
        }
    }

    @Data
    public static class ToolCall {
        private String toolName;
        private String input;
        private String output;
        private long durationMs;

        public ToolCall(String toolName, String input, String output, long durationMs) {
            this.toolName = toolName;
            this.input = input;
            this.output = output;
            this.durationMs = durationMs;
        }
    }
}
