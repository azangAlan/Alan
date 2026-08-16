package com.qcby.agent.controller;

import com.qcby.agent.dto.ChatRequest;
import com.qcby.agent.dto.ChatResponse;
import com.qcby.agent.service.AgentService;
import com.qcby.agent.service.FileParseService;
import com.qcby.agent.tool.ToolRegistry;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyEmitter;

import java.io.IOException;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

@Slf4j
@RestController
@RequestMapping("/api/agent")
public class AgentController {

    @Autowired
    private AgentService agentService;

    @Autowired
    private ToolRegistry toolRegistry;

    @Autowired
    private FileParseService fileParseService;

    @Autowired
    private ObjectMapper objectMapper;

    private final ExecutorService executor = Executors.newCachedThreadPool();

    private static final String ATTR_CURRENT_USER_ID = "currentUserId";

    private Integer resolveUserId(HttpServletRequest request, Integer bodyUserId) {
        Object attr = request.getAttribute(ATTR_CURRENT_USER_ID);
        if (attr != null) {
            try {
                if (attr instanceof Number) {
                    int uid = ((Number) attr).intValue();
                    if (uid != 0 || bodyUserId == null) {
                        return uid;
                    }
                } else {
                    int uid = Integer.parseInt(String.valueOf(attr));
                    if (uid != 0 || bodyUserId == null) {
                        return uid;
                    }
                }
            } catch (Exception ignore) {
            }
        }
        return bodyUserId;
    }

    @PostMapping("/send")
    public ChatResponse chat(@RequestBody ChatRequest request) {
        log.info("Received chat request: userId={}, conversationId={}",
                request.getUserId(), request.getConversationId());
        return agentService.chat(request);
    }

    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseBodyEmitter streamChat(@RequestBody ChatRequest request,
                                          HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-cache");
        response.setHeader("X-Accel-Buffering", "no");
        response.setContentType(MediaType.TEXT_EVENT_STREAM_VALUE);

        ResponseBodyEmitter emitter = new ResponseBodyEmitter(300000L);
        AtomicBoolean completed = new AtomicBoolean(false);

        emitter.onCompletion(() -> completed.set(true));
        emitter.onTimeout(() -> {
            completed.set(true);
            emitter.complete();
        });
        emitter.onError(e -> completed.set(true));

        boolean hasAttachments = request.getAttachments() != null && !request.getAttachments().isEmpty();
        boolean hasMessage = request.getMessage() != null && !request.getMessage().isBlank();
        if (!hasMessage && !hasAttachments) {
            executor.execute(() -> {
                try {
                    sendEvent(emitter, Map.of("type", "error", "content", "消息内容不能为空，请输入有效内容或上传文件"));
                    sendEvent(emitter, Map.of("type", "done"));
                    emitter.complete();
                } catch (IOException ignored) {
                    emitter.complete();
                }
            });
            return emitter;
        }

        String previewMsg = hasMessage
                ? request.getMessage().substring(0, Math.min(50, request.getMessage().length())).replaceAll("\\s+", " ")
                : "[attachments:" + request.getAttachments().size() + "]";
        log.info("Stream chat: userId={}, conversationId={}, preview={}",
                request.getUserId(), request.getConversationId(), previewMsg);

        executor.execute(() -> {
            long reqStartAt = System.currentTimeMillis();
            try {
                agentService.streamChat(
                    request,
                    token -> {
                        if (completed.get()) return;
                        try {
                            Map<String, Object> data = Map.of("type", "token", "content", token);
                            sendEvent(emitter, data);
                        } catch (IOException e) {
                            log.debug("Send token failed: {}", e.getMessage());
                        }
                    },
                    event -> {
                        if (completed.get()) return;
                        try {
                            Map<String, Object> eventData = new HashMap<>();
                            eventData.put("type", event.getType());
                            if (event.getContent() != null) eventData.put("content", event.getContent());
                            if (event.getToolName() != null) eventData.put("tool", event.getToolName());
                            if (event.getToolArgs() != null) eventData.put("args", event.getToolArgs());
                            sendEvent(emitter, eventData);
                        } catch (IOException e) {
                            log.debug("Send event failed: {}", e.getMessage());
                        }
                    },
                    () -> {
                        if (completed.compareAndSet(false, true)) {
                            try {
                                long durationMs = System.currentTimeMillis() - reqStartAt;
                                Map<String, Object> doneData = new HashMap<>();
                                doneData.put("type", "done");
                                doneData.put("durationMs", durationMs);
                                sendEvent(emitter, doneData);
                                emitter.complete();
                            } catch (IOException e) {
                                emitter.complete();
                            }
                        }
                    },
                    error -> {
                        if (completed.compareAndSet(false, true)) {
                            try {
                                sendEvent(emitter, Map.of("type", "error", "content", error.getMessage()));
                                emitter.complete();
                            } catch (IOException e) {
                                emitter.completeWithError(e);
                            }
                        }
                    }
                );
            } catch (Exception e) {
                log.error("Stream chat failed", e);
                if (completed.compareAndSet(false, true)) {
                    try {
                        sendEvent(emitter, Map.of("type", "error", "content", e.getMessage()));
                    } catch (Exception ignored) {}
                    emitter.complete();
                }
            }
        });

        return emitter;
    }

    private void sendEvent(ResponseBodyEmitter emitter, Map<String, Object> data) throws IOException {
        String json = objectMapper.writeValueAsString(data);
        emitter.send("data: " + json + "\n\n", MediaType.TEXT_EVENT_STREAM);
    }

    @DeleteMapping("/conversation")
    public Map<String, Object> deleteConversation(
            @RequestParam(required = false) Integer userId,
            @RequestParam String conversationId,
            HttpServletRequest request) {
        Integer effectiveUserId = resolveUserId(request, userId);
        if (effectiveUserId == null) {
            effectiveUserId = 0;
        }
        log.info("Delete conversation: resolvedUserId={}, originalParamUserId={}, conversationId={}",
                effectiveUserId, userId, conversationId);
        agentService.deleteConversation(effectiveUserId, conversationId);
        return Map.of("status", "deleted", "userId", effectiveUserId);
    }

    @PostMapping("/conversation/clear")
    public Map<String, Object> clearConversation(
            @RequestBody Map<String, Object> body,
            HttpServletRequest request) {
        Integer bodyUserId = body.get("userId") != null ? ((Number) body.get("userId")).intValue() : null;
        String conversationId = (String) body.get("conversationId");
        Integer effectiveUserId = resolveUserId(request, bodyUserId);
        if (effectiveUserId == null) {
            effectiveUserId = 1;
        }
        log.info("Clear conversation memory: resolvedUserId={}, originalBodyUserId={}, conversationId={}",
                effectiveUserId, bodyUserId, conversationId);
        agentService.clearConversationMemory(effectiveUserId, conversationId);
        return Map.of("status", "cleared", "userId", effectiveUserId);
    }

    @GetMapping("/tools")
    public Map<String, Object> getTools() {
        return Map.of("tools", toolRegistry.getAllTools());
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, Object> uploadFile(@RequestParam("file") MultipartFile file) throws IOException {
        String filename = file.getOriginalFilename();
        log.info("File upload: {}, size: {} bytes", filename, file.getSize());

        if (filename == null || filename.isBlank()) {
            return Map.of("error", "文件名为空");
        }

        if (FileParseService.isImage(filename)) {
            String base64 = Base64.getEncoder().encodeToString(file.getBytes());
            String mimeType = file.getContentType() != null ? file.getContentType() : "image/png";
            String dataUrl = "data:" + mimeType + ";base64," + base64;
            return Map.of(
                "type", "image",
                "content", dataUrl,
                "filename", filename
            );
        }

        String text = fileParseService.extractText(file);
        return Map.of(
            "type", "document",
            "content", text,
            "filename", filename
        );
    }
}
