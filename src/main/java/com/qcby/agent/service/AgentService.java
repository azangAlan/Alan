package com.qcby.agent.service;

import com.qcby.agent.dto.ChatRequest;
import com.qcby.agent.dto.ChatResponse;
import com.qcby.agent.dto.ToolCallRequest;
import com.qcby.agent.llm.LlmClient;
import com.qcby.agent.llm.PromptTemplateManager;
import com.qcby.agent.memory.MemorySystem;
import com.qcby.agent.observability.AgentTracer;
import com.qcby.agent.planner.ReActPlanner;
import com.qcby.agent.rag.RagService;
import com.qcby.agent.reflection.Reflector;
import com.qcby.agent.security.SecurityManager;
import com.qcby.agent.tool.ToolExecutor;
import com.qcby.agent.tool.ToolRegistry;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
public class AgentService {

    @Autowired
    private LlmClient llmClient;

    @Autowired
    private MemorySystem memorySystem;

    @Autowired
    private SecurityManager securityManager;

    @Autowired
    private AgentTracer agentTracer;

    @Autowired
    private RagService ragService;

    @Autowired
    private com.qcby.agent.tool.ToolNecessityGate toolNecessityGate;

    @Autowired
    private com.qcby.agent.tool.FunctionCallingService functionCallingService;

    @Autowired
    private com.qcby.agent.memory.LongTermMemoryWriter longTermMemoryWriter;

    @Autowired
    private ToolRegistry toolRegistry;

    @Autowired
    private ToolExecutor toolExecutor;

    @Autowired
    private PromptTemplateManager promptTemplateManager;

    @Autowired
    private ReActPlanner planner;

    @Autowired
    private Reflector reflector;

    @Value("${app.agent.max-iterations:5}")
    private Integer maxIterations;

    @Value("${app.llm.default-model:qwen-turbo}")
    private String defaultModel;

    private final ObjectMapper objectMapper = new ObjectMapper();

    public ChatResponse chat(ChatRequest request) {
        String sessionId = buildSessionId(request.getUserId(), request.getConversationId());
        agentTracer.startTrace(sessionId);

        if (!securityManager.checkContent(request.getMessage())) {
            return ChatResponse.builder()
                    .content("您的请求包含敏感内容，请重新输入")
                    .sessionId(sessionId)
                    .build();
        }

        if (!securityManager.checkPromptInjection(request.getMessage())) {
            return ChatResponse.builder()
                    .content("检测到恶意输入，请重新输入")
                    .sessionId(sessionId)
                    .build();
        }

        if (!securityManager.checkRateLimit(String.valueOf(request.getUserId()))) {
            return ChatResponse.builder()
                    .content("请求过于频繁，请稍后重试")
                    .sessionId(sessionId)
                    .build();
        }

        agentTracer.addEvent(sessionId, "MESSAGE_RECEIVED", request.getMessage());
        memorySystem.addShortTermMemory(sessionId, "user", request.getMessage());

        // 模型标签（同步路径通过 modelTag 字段返回）
        String effectiveModelSync = (request.getModel() != null && !request.getModel().isBlank())
                ? request.getModel() : defaultModel;
        boolean isDeepSeekSync = !effectiveModelSync.startsWith("qwen");

        // ===== 同步 chat() 也要处理附件：PDF / 文档 / 图片（之前只在流式路径处理，导致同步丢图） =====
        StringBuilder docContextSync = new StringBuilder();
        final java.util.List<String> imageBase64ListSync = new java.util.ArrayList<>();
        boolean hasImagesSync = false;
        boolean hasDocumentsSync = false;
        String userMessageSync = request.getMessage();
        if (request.getAttachments() != null && !request.getAttachments().isEmpty()) {
            for (com.qcby.agent.dto.Attachment att : request.getAttachments()) {
                if ("document".equals(att.getType())) {
                    docContextSync.append("[用户上传的文档: ").append(att.getFilename()).append("]\n");
                    docContextSync.append(att.getContent()).append("\n\n");
                } else if ("image".equals(att.getType())) {
                    imageBase64ListSync.add(att.getContent());
                }
            }
            hasImagesSync = !imageBase64ListSync.isEmpty();
            hasDocumentsSync = docContextSync.length() > 0;
            if (hasDocumentsSync && !hasImagesSync) {
                userMessageSync = docContextSync.toString() + "用户问题：" + userMessageSync;
            }
        }

        // ★ DeepSeek 纯文本模型收到图片：直接提示用户换 Qwen
        if (hasImagesSync && isDeepSeekSync) {
            String warnMsg = "⚠️ **当前使用的是 " + effectiveModelSync
                    + "（纯文本模型，不支持图片识别）**，无法分析你上传的图片。\n\n"
                    + "👉 请切换到 **Qwen Plus** 或 **Qwen Max** 模型（页面右上角），它们支持图片识别。";
            log.warn("Sync: Image blocked for DeepSeek model={}, images={}", effectiveModelSync, imageBase64ListSync.size());
            return ChatResponse.builder()
                    .content(warnMsg)
                    .modelTag(effectiveModelSync)
                    .sessionId(sessionId)
                    .conversationId(request.getConversationId())
                    .build();
        }

        String response;
        try {
            // ★ 图片分析：走 FunctionCalling 视觉模型路径（和流式保持一致），避免丢图
            if (hasImagesSync) {
                log.info("Sync chat route: hasImages=true, using FunctionCalling vision path");
                final StringBuilder fcResp = new StringBuilder();
                // 清空历史 + RAG，避免幻觉
                String conversationHistory = "";
                RagContextResult ragForImage = new RagContextResult("", 0.0, 0, "");
                functionCallingService.execute(
                        userMessageSync, "", request.getModel(),
                        conversationHistory, imageBase64ListSync,
                        null,
                        token -> { if (token != null) fcResp.append(token); }
                );
                response = fcResp.toString();
                if (response.isBlank()) response = "图片分析失败：未收到视觉模型响应。";
                else {
                    memorySystem.addShortTermMemory(sessionId, "assistant", response);
                    return ChatResponse.builder()
                            .content(response)
                            .modelTag(effectiveModelSync)
                            .sessionId(sessionId)
                            .conversationId(request.getConversationId())
                            .build();
                }
            } else {
                response = executeReActLoop(sessionId, request.getUserId(),
                        userMessageSync, request.getModel(), null);

                // 如果 executeReActLoop 返回空（工具门控跳过），直接用 LLM 回答
                if (response == null || response.isEmpty()) {
                    log.info("Sync chat: tools skipped, calling LLM directly");
                    String conversationHistory = buildConversationHistory(sessionId);
                    RagContextResult ragResult = buildRagContextWithScore(userMessageSync, request.getUserId());
                    String pastReflections = getPastReflections(sessionId);
                    String finalPrompt = buildFinalPrompt(userMessageSync, ragResult.context, "",
                            conversationHistory, pastReflections);
                    response = llmClient.chat(request.getModel(), sessionId, finalPrompt);
                }
            }

            agentTracer.endTrace(sessionId, true, response);
        } catch (Exception e) {
            log.error("Agent execution failed", e);
            agentTracer.endTrace(sessionId, false, e.getMessage());
            response = "Agent执行失败: " + e.getMessage();
        }

        memorySystem.addShortTermMemory(sessionId, "assistant", response);

        return ChatResponse.builder()
                .content(response)
                .modelTag(effectiveModelSync)
                .sessionId(sessionId)
                .conversationId(request.getConversationId())
                .build();
    }

    /**
     * 流式聊天（带工具调用）
     * 
     * 流程：
     *   1. RAG 检索知识库
     *   2. 运行 ReAct 循环（非流式）→ 决定是否需要工具 → 执行工具
     *      每步通过 eventCallback 发送 SSE 事件（thought/tool_call/tool_result）
     *   3. 工具调用完成后，流式输出最终回答
     */
    public void streamChat(ChatRequest request,
                           java.util.function.Consumer<String> tokenCallback,
                           java.util.function.Consumer<ToolEvent> eventCallback,
                           Runnable onComplete,
                           java.util.function.Consumer<Throwable> onError) {
        String sessionId = buildSessionId(request.getUserId(), request.getConversationId());

        // 安全检查
        if (!securityManager.checkContent(request.getMessage())) {
            tokenCallback.accept("您的请求包含敏感内容，请重新输入");
            if (onComplete != null) onComplete.run();
            return;
        }
        if (!securityManager.checkPromptInjection(request.getMessage())) {
            tokenCallback.accept("检测到恶意输入，请重新输入");
            if (onComplete != null) onComplete.run();
            return;
        }
        if (!securityManager.checkRateLimit(String.valueOf(request.getUserId()))) {
            tokenCallback.accept("请求过于频繁，请稍后重试");
            if (onComplete != null) onComplete.run();
            return;
        }

        memorySystem.addShortTermMemory(sessionId, "user", request.getMessage());
        StringBuilder fullResponse = new StringBuilder();
        long startTime = System.currentTimeMillis();

        // 心跳：只发 1 次"处理中"状态，第一个 token 到达时立刻停
        java.util.concurrent.atomic.AtomicBoolean keepHeartbeat = new java.util.concurrent.atomic.AtomicBoolean(true);
        java.util.concurrent.ScheduledExecutorService heartbeatExec =
                java.util.concurrent.Executors.newSingleThreadScheduledExecutor(r -> {
                    Thread t = new Thread(r, "thought-heartbeat");
                    t.setDaemon(true);
                    return t;
                });
        // 仅 6 秒时补发 1 次（真的慢了才提示），之后停
        java.util.concurrent.atomic.AtomicInteger hbCount = new java.util.concurrent.atomic.AtomicInteger(0);
        heartbeatExec.scheduleAtFixedRate(() -> {
            if (!keepHeartbeat.get()) return;
            int cnt = hbCount.incrementAndGet();
            if (cnt >= 1) { keepHeartbeat.set(false); return; }
            try {
                eventCallback.accept(new ToolEvent("thought",
                        "⏳ 思考中，马上就好...", null, null));
            } catch (Exception ignore) {}
        }, 6, 6, java.util.concurrent.TimeUnit.SECONDS);

        // token 回调包装：第一个 token 到达时立刻停止心跳
        java.util.function.Consumer<String> wrappedTokenCallback = token -> {
            if (keepHeartbeat.getAndSet(false)) {
                heartbeatExec.shutdownNow();
            }
            fullResponse.append(token);
            tokenCallback.accept(token);
        };

        // ★ 关键优化：只发 1 条初始 thought，不再发多条状态
        eventCallback.accept(new ToolEvent("thought", "🚀 正在处理...", null, null));

        try {
            // Step -1: 推送模型标签（回答顶部显示）
            String effectiveModel = (request.getModel() != null && !request.getModel().isBlank())
                    ? request.getModel() : defaultModel;
            eventCallback.accept(new ToolEvent("model_tag", effectiveModel, null, null));
            boolean isDeepSeekModel = !effectiveModel.startsWith("qwen");

            // Step 0: 处理附件
            StringBuilder docContext = new StringBuilder();
            List<String> imageBase64List = new java.util.ArrayList<>();
            if (request.getAttachments() != null && !request.getAttachments().isEmpty()) {
                for (com.qcby.agent.dto.Attachment att : request.getAttachments()) {
                    if ("document".equals(att.getType())) {
                        docContext.append("[用户上传的文档: ").append(att.getFilename()).append("]\n");
                        docContext.append(att.getContent()).append("\n\n");
                    } else if ("image".equals(att.getType())) {
                        imageBase64List.add(att.getContent());
                    }
                }
            }

            boolean hasImages = !imageBase64List.isEmpty();
            boolean hasDocuments = docContext.length() > 0;

            // ★ DeepSeek 纯文本模型收到图片：直接提示用户换 Qwen，不浪费 token
            if (hasImages && isDeepSeekModel) {
                String warnMsg = "⚠️ **当前使用的是 " + effectiveModel
                        + "（纯文本模型，不支持图片识别）**，无法分析你上传的图片。\n\n"
                        + "👉 请切换到 **Qwen Plus** 或 **Qwen Max** 模型（页面右上角），它们支持图片识别，"
                        + "包括 OCR 文字提取、表格识别、图表分析等。";
                log.warn("Image blocked for DeepSeek model={}, images={}", effectiveModel, imageBase64List.size());
                eventCallback.accept(new ToolEvent("error", warnMsg, null, null));
                keepHeartbeat.set(false);
                heartbeatExec.shutdownNow();
                long dur = System.currentTimeMillis() - startTime;
                if (onComplete != null) onComplete.run();
                agentTracer.endTrace(sessionId, true, warnMsg);
                return;
            }

            String userMessage = request.getMessage();
            if (hasDocuments && !hasImages) {
                userMessage = docContext.toString() + "用户问题：" + userMessage;
            }
            String extraDocPrefix = "";
            if (hasDocuments && hasImages) {
                extraDocPrefix = "assistant: [本次对话用户同时上传了以下文档，作为背景知识供参考：" + docContext.toString().replace("\n", " ").trim() + "]\n";
            }

            String conversationHistory = buildConversationHistory(sessionId);
            if (extraDocPrefix.length() > 0) {
                conversationHistory = extraDocPrefix + conversationHistory;
            }
            // Step 1: RAG 检索（快速，不推状态）
            RagContextResult ragResult = buildRagContextWithScore(userMessage, request.getUserId());

            // 图片分析时：强制清空历史对话 + RAG 上下文，防止旧记忆/知识库干扰图片理解
            if (hasImages) {
                log.info("Image detected: clearing conversation history and RAG context to prevent hallucination");
                conversationHistory = "";
                sanitizeHistoryForImage(conversationHistory);
                ragResult = new RagContextResult("", 0.0, 0, "");
            }

            // ★★★ 关键优化：流程路由 → 走最快的路径 ★★★
            // 三种路径，从快到慢：
            //   A. 有图片 → 必须走 FunctionCalling（需要视觉模型）
            //   B. 明确需要实时/外部数据（含搜索/实时关键词）→ 走 FunctionCalling + tools
            //   C. 其他所有情况 → 直接 llmClient.chatStreaming（最快，纯流式，不带tools）
            //
            // 【之前的问题】：知识库无命中也走 FC+tools，导致大多数问题都走慢路径
            boolean hasRealtimeKeyword = toolNecessityGate.hasRealtimeKeyword(userMessage);
            boolean useFunctionCalling = hasImages || hasRealtimeKeyword;

            if (useFunctionCalling) {
                log.info("Route: Function Calling (hasImages={}, hasRealtimeKeyword={})", hasImages, hasRealtimeKeyword);
                // ★ 优化：不再发单独的"准备调用工具" thought，合并到 FC 内部的"正在分析问题"
            } else {
                log.info("Route: Direct Streaming Chat (fast path)");
            }

            // Step 2: 执行路由分支
            String toolObservations = "";
            String directAnswer = null;
            if (useFunctionCalling) {
                final String histForFc = conversationHistory;
                final String msgForFc = userMessage;
                com.qcby.agent.tool.FunctionCallingService.FunctionCallResult fcResult =
                    functionCallingService.execute(
                        msgForFc, ragResult.context, request.getModel(),
                        histForFc, imageBase64List,
                        new com.qcby.agent.tool.FunctionCallingService.EventCallback() {
                            @Override
                            public void onThought(String thought) {
                                // 过滤：只推有用的 thought（不含"耗时 X 秒"），避免刷屏
                                if (thought.contains("耗时") || thought.contains("响应完成")) return;
                                eventCallback.accept(new ToolEvent("thought", thought, null, null));
                            }
                            @Override
                            public void onToolCall(String toolName, String args) {
                                eventCallback.accept(new ToolEvent("tool_call", null, toolName, args));
                            }
                            @Override
                            public void onToolResult(String toolName, String result) {
                                eventCallback.accept(new ToolEvent("tool_result", result, toolName, null));
                            }
                        },
                        wrappedTokenCallback);  // 真流式 token 回调
                toolObservations = fcResult.observations;
                directAnswer = fcResult.finalAnswer;

                // 反思机制（达到最大迭代）
                if (directAnswer == null && fcResult.toolsUsed) {
                    triggerReflection(sessionId, request.getMessage(), toolObservations,
                            null, "Reached max iterations without final answer", eventCallback);
                }
            }

            // Step 3: 收尾
            if (directAnswer != null && !directAnswer.isBlank()) {
                // FC 路径：content 已经通过 wrappedTokenCallback 真流式推送过
                log.debug("FC path: {} chars already streamed", directAnswer.length());
                keepHeartbeat.set(false);
                heartbeatExec.shutdownNow();
                if (fullResponse.length() == 0) {
                    fullResponse.append(directAnswer);
                }
                memorySystem.addShortTermMemory(sessionId, "assistant", fullResponse.toString());
                final String histForMemory = conversationHistory + "\nuser: " + request.getMessage()
                        + "\nassistant: " + fullResponse.toString();
                longTermMemoryWriter.summarizeAndStore(sessionId, request.getUserId(), histForMemory);
                if (onComplete != null) onComplete.run();
            } else {
                // 直接流式路径：构建 Prompt 并用 llmClient 拉流
                String pastReflections = getPastReflections(sessionId);
                String finalPrompt = buildFinalPrompt(userMessage, ragResult.context, toolObservations,
                        conversationHistory, pastReflections);
                String model = request.getModel();
                eventCallback.accept(new ToolEvent("thought", "✨ 生成回答中...", null, null));
                String finalConversationHistory = conversationHistory;
                llmClient.chatStreaming(
                    model, sessionId, finalPrompt,
                    wrappedTokenCallback,  // 第一个 token 到立刻停心跳
                    () -> {
                        keepHeartbeat.set(false);
                        heartbeatExec.shutdownNow();
                        memorySystem.addShortTermMemory(sessionId, "assistant", fullResponse.toString());
                        final String histForMemory = finalConversationHistory + "\nuser: " + request.getMessage()
                                + "\nassistant: " + fullResponse.toString();
                        longTermMemoryWriter.summarizeAndStore(sessionId, request.getUserId(), histForMemory);
                        if (onComplete != null) onComplete.run();
                    },
                    error -> {
                        keepHeartbeat.set(false);
                        heartbeatExec.shutdownNow();
                        log.error("Agent streaming failed", error);
                        if (onError != null) onError.accept(error);
                    }
                );
            }
        } catch (Exception e) {
            keepHeartbeat.set(false);
            heartbeatExec.shutdownNow();
            log.error("Agent execution failed", e);
            triggerReflection(sessionId, request.getMessage(), "",
                    null, e.getMessage(), eventCallback);
            if (onError != null) onError.accept(e);
        }
    }

    /**
     * 任务10：触发 Agent 反思机制
     *
     * 当 Agent 执行失败（异常、达到最大迭代、工具错误）时调用。
     * 反思流程：
     *   1. 用 reflection 模板构建提示词，包含目标、执行历史、结果、错误
     *   2. 调用 LLM 分析：犯了什么错？缺少什么信息？下次该怎么做？
     *   3. 通过 SSE 发送 "reflection" 事件供前端可视化
     *   4. 把反思结果存入短期记忆（供本轮后续使用）和长期记忆（供未来改进）
     *
     * @param sessionId        会话 ID
     * @param goal             任务目标（用户的问题）
     * @param executionHistory 执行历史（工具观察结果等）
     * @param result           最终结果（可能为 null）
     * @param error            错误信息（可能为 null）
     * @param eventCallback    SSE 事件回调
     */
    private void triggerReflection(String sessionId, String goal, String executionHistory,
                                   String result, String error,
                                   java.util.function.Consumer<ToolEvent> eventCallback) {
        try {
            log.info("Triggering reflection for session {}", sessionId);
            String reflection = reflector.reflect(goal, executionHistory,
                    result != null ? result : "", error);

            // 通过 SSE 发送反思事件供前端可视化
            if (eventCallback != null) {
                eventCallback.accept(new ToolEvent("reflection", reflection, null, null));
            }

            // 存入短期记忆（本轮后续可用）和长期记忆（未来改进）
            reflector.storeReflection(sessionId, reflection);
            log.info("Reflection stored for session {}: {} chars", sessionId, reflection.length());
        } catch (Exception e) {
            log.error("Reflection itself failed (ironic): {}", e.getMessage(), e);
        }
    }

    /**
     * 构建最终 Prompt（包含历史对话 + RAG 上下文 + 工具观察结果）
     *
     * @param userMessage 当前用户消息
     * @param ragContext  RAG 检索的上下文
     * @param toolObservations 工具观察结果
     * @param conversationHistory 对话历史（"user: xxx\nassistant: yyy"）
     */
    private String buildFinalPrompt(String userMessage, String ragContext, String toolObservations,
                                     String conversationHistory, String pastReflections) {
        StringBuilder prompt = new StringBuilder();

        // 注入对话历史（让 LLM 理解追问、指代）
        if (conversationHistory != null && !conversationHistory.isBlank()) {
            prompt.append("=== 对话历史 ===\n");
            prompt.append(conversationHistory).append("\n\n");
        }

        // 任务10：注入历史反思教训（让 Agent 从过去的错误中学习，避免重复犯错）
        if (pastReflections != null && !pastReflections.isBlank()) {
            prompt.append("=== 历史教训（来自反思） ===\n");
            prompt.append(pastReflections).append("\n\n");
        }

        // 如果有工具观察结果，指示 LLM 基于观察结果回答
        if (toolObservations != null && !toolObservations.isBlank()) {
            prompt.append("请根据以下搜索结果和观察来回答用户的问题。\n\n");
            prompt.append("=== 搜索结果与观察 ===\n");
            prompt.append(toolObservations).append("\n\n");
        }

        // 如果有 RAG 上下文
        if (ragContext != null && !ragContext.isBlank()) {
            prompt.append("=== 知识库参考 ===\n");
            prompt.append(ragContext).append("\n\n");
        }

        prompt.append("=== 用户问题 ===\n");
        prompt.append(userMessage);

        prompt.append("\n\n注意: 如果用户的问题涉及之前的上下文（如'它'、'那个'、'这个'），");
        prompt.append("请先从对话历史中找到对应内容再回答。");

        return prompt.toString();
    }

    /**
     * 构建对话历史文本（从 Redis 短期记忆中取）
     *
     * 策略：
     *   1. 取出 Redis 中当前 session 的所有消息
     *   2. 排除最后一条（因为最后一条是本次 user 消息，已经在 userMessage 参数里）
     *   3. 拼接成 "user: xxx\nassistant: yyy" 格式
     *   4. 控制总长度，防止超出 token 限制（最多保留最近 10 条）
     *
     * @param sessionId 会话 ID
     * @return 对话历史文本，如无历史返回空字符串
     */
    /**
     * 清理历史对话：当用户发送图片时，截断历史中过长的消息
     * 防止之前上传的文档内容干扰图片分析
     */
    private String sanitizeHistoryForImage(String history) {
        String[] lines = history.split("\n");
        StringBuilder result = new StringBuilder();
        for (String line : lines) {
            if (line == null || line.isBlank()) continue;
            // 如果是用户消息且包含文档标记，截断它
            if (line.startsWith("user:") && line.contains("[用户上传的文档")) {
                result.append("user: [用户上传过文档，已省略内容]\n");
                continue;
            }
            // 如果是过长的消息（>200字），截断
            String content = line.contains(":") ? line.substring(line.indexOf(':') + 1).trim() : line;
            if (content.length() > 200) {
                String prefix = line.substring(0, line.indexOf(':') + 1);
                result.append(prefix).append(content, 0, 200).append("...(已截断)\n");
            } else {
                result.append(line).append("\n");
            }
        }
        return result.toString().trim();
    }

    private String buildConversationHistory(String sessionId) {
        try {
            List<String> messages = memorySystem.getShortTermMemory(sessionId);
            if (messages == null || messages.size() <= 1) {
                // 没有历史或只有本次消息
                return "";
            }

            // 排除最后一条（本次 user 消息）
            int endIndex = messages.size() - 1;
            // 最多保留最近 10 条历史
            int startIndex = Math.max(0, endIndex - 10);

            StringBuilder history = new StringBuilder();
            for (int i = startIndex; i < endIndex; i++) {
                String msg = messages.get(i);
                if (msg != null && !msg.isBlank()) {
                    history.append(msg).append("\n");
                }
            }

            String result = history.toString().trim();
            log.debug("Built conversation history: {} messages, {} chars", endIndex - startIndex, result.length());
            return result;
        } catch (Exception e) {
            log.warn("Failed to build conversation history: {}", e.getMessage());
            return "";
        }
    }

    /**
     * 任务10：从短期记忆中提取历史反思教训
     *
     * ReflectorImpl.storeReflection() 把反思存为 "reflection: ..." 格式的消息。
     * 本方法从 Redis 短期记忆中筛选出反思条目，用于注入 buildFinalPrompt，
     * 让 Agent 在后续回答时参考过去的错误教训，实现"反思并改进"。
     *
     * @param sessionId 会话 ID
     * @return 历史反思文本，如无反思返回空字符串
     */
    private String getPastReflections(String sessionId) {
        try {
            List<String> messages = memorySystem.getShortTermMemory(sessionId);
            if (messages == null || messages.isEmpty()) {
                return "";
            }

            StringBuilder reflections = new StringBuilder();
            int count = 0;
            for (String msg : messages) {
                if (msg != null && msg.startsWith("反思:")) {
                    // 去掉 "反思:" 前缀，只保留反思内容
                    String content = msg.substring("反思:".length());
                    reflections.append("- ").append(content).append("\n");
                    count++;
                }
            }

            String result = reflections.toString().trim();
            if (count > 0) {
                log.debug("Retrieved {} reflection(s) for session {}", count, sessionId);
            }
            return result;
        } catch (Exception e) {
            log.warn("Failed to retrieve past reflections: {}", e.getMessage());
            return "";
        }
    }

    /**
     * 构建 RAG 上下文（从知识库检索相关内容）并返回分数信息
     * 分数 + 最佳内容用于后续工具必要性判断
     */
    private RagContextResult buildRagContextWithScore(String userMessage, Integer userId) {
        try {
            if (ragService.isKnowledgeBaseEmpty()) {
                return new RagContextResult("", 0.0, 0, "");
            }
            List<RagService.RetrievalResult> results = ragService.retrieve(userMessage, 3);
            List<RagService.RetrievalResult> filtered = results.stream()
                    .filter(r -> r.getScore() > 0.3)
                    .collect(Collectors.toList());

            if (filtered.isEmpty()) return new RagContextResult("", 0.0, 0, "");

            StringBuilder context = new StringBuilder();
            double maxScore = 0.0;
            String bestContent = "";
            for (int i = 0; i < filtered.size(); i++) {
                RagService.RetrievalResult r = filtered.get(i);
                if (r.getScore() > maxScore) {
                    maxScore = r.getScore();
                    bestContent = r.getContent();
                }
                context.append("【Reference ").append(i + 1).append("】\n")
                       .append(r.getContent()).append("\n\n");
            }
            return new RagContextResult(context.toString(), maxScore, filtered.size(), bestContent);
        } catch (Exception e) {
            log.warn("RAG context building failed: {}", e.getMessage());
            return new RagContextResult("", 0.0, 0, "");
        }
    }

    /**
     * RAG 检索结果包装类（包含上下文文本 + 最高分 + 命中数 + 最佳命中内容）
     */
    private static class RagContextResult {
        final String context;
        final double topScore;
        final int hitCount;
        final String bestContent;  // 最佳命中的内容文本，用于相关性检查

        RagContextResult(String context, double topScore, int hitCount, String bestContent) {
            this.context = context;
            this.topScore = topScore;
            this.hitCount = hitCount;
            this.bestContent = bestContent;
        }
    }

    /**
     * 同步执行 ReAct 循环（用于非流式 chat 接口）
     */
    private String executeReActLoop(String sessionId, Integer userId, String goal, String model,
                                    java.util.function.Consumer<ToolEvent> eventCallback) {
        StringBuilder observations = new StringBuilder();
        RagContextResult ragResult = buildRagContextWithScore(goal, userId);
        String ragContext = ragResult.context;

        // 同步接口也应用工具必要性门控
        if (!toolNecessityGate.shouldUseTools(goal, ragResult.topScore, ragResult.hitCount, ragResult.bestContent)) {
            log.info("Sync chat: skipping ReAct (tools not needed)");
            return ""; // 由上层 buildFinalPrompt + LLM 直接回答
        }

        for (int iteration = 0; iteration < maxIterations; iteration++) {
            String toolsJson = toolRegistry.getToolsAsJson();
            List<String> shortTermMemory = memorySystem.getShortTermMemory(sessionId);

            String prompt = promptTemplateManager.renderTemplate("react", Map.of(
                "task", goal,
                "history", String.join("\n", shortTermMemory),
                "tools", toolsJson,
                "longTermMemory", ragContext,
                "observations", observations.toString()
            ));

            String response = llmClient.chat(model, sessionId, prompt);
            List<com.qcby.agent.dto.TaskPlan.Step> steps = planner.parseSteps(response);
            if (steps.isEmpty()) return response;

            com.qcby.agent.dto.TaskPlan.Step step = steps.get(0);
            if ("finish".equals(step.getAction())) {
                return extractSummary(step.getToolArgs());
            }

            try {
                ToolCallRequest toolCallRequest = buildToolCallRequest(step);
                Object result = toolExecutor.execute(toolCallRequest);
                String resultStr = String.valueOf(result);
                if (resultStr.length() > 3000) {
                    resultStr = resultStr.substring(0, 3000) + "...(truncated)";
                }
                observations.append("Observation: ").append(resultStr).append("\n\n");
                memorySystem.addShortTermMemory(sessionId, "system", "Observation: " + resultStr);
            } catch (Exception e) {
                log.error("Tool execution failed", e);
                observations.append("Error: ").append(e.getMessage()).append("\n\n");
            }
        }
        return "任务执行超时，请简化问题后重试";
    }

    private ToolCallRequest buildToolCallRequest(com.qcby.agent.dto.TaskPlan.Step step) {
        ToolCallRequest request = new ToolCallRequest();
        request.setToolName(step.getAction());
        try {
            String toolArgs = step.getToolArgs();
            if (toolArgs != null && !toolArgs.isBlank()) {
                Map<String, Object> args = objectMapper.readValue(toolArgs, new TypeReference<Map<String, Object>>() {});
                request.setArguments(args);
            } else {
                request.setArguments(new HashMap<>());
            }
        } catch (Exception e) {
            log.warn("Failed to parse tool args: {}, using empty map", step.getToolArgs());
            request.setArguments(new HashMap<>());
        }
        return request;
    }

    private String extractSummary(String toolArgs) {
        if (toolArgs == null || toolArgs.isBlank()) return "任务已完成";
        try {
            Map<String, Object> args = objectMapper.readValue(toolArgs, new TypeReference<Map<String, Object>>() {});
            if (args.containsKey("summary")) {
                return String.valueOf(args.get("summary"));
            }
        } catch (Exception e) {
            log.debug("Failed to parse summary, returning raw: {}", toolArgs);
        }
        return toolArgs;
    }

    public void deleteConversation(Integer userId, String conversationId) {
        memorySystem.clearAllMemory(userId, conversationId);
    }

    public void clearConversationMemory(Integer userId, String conversationId) {
        String sessionId = buildSessionId(userId, conversationId);
        memorySystem.clearShortTermMemory(sessionId);
        log.info("Cleared conversation memory for session={}", sessionId);
    }

    private String buildSessionId(Integer userId, String conversationId) {
        String uid = (userId == null) ? "0" : String.valueOf(userId);
        String cid = (conversationId == null || conversationId.isBlank()) ? "default" : conversationId;
        return uid + "_" + cid;
    }

    /**
     * 工具事件（用于前端可视化）
     */
    @Data
    public static class ToolEvent {
        private final String type;      // thought | tool_call | tool_result | tool_error
        private final String content;   // 事件内容
        private final String toolName;  // 工具名称
        private final String toolArgs;  // 工具参数（JSON）

        public ToolEvent(String type, String content, String toolName, String toolArgs) {
            this.type = type;
            this.content = content;
            this.toolName = toolName;
            this.toolArgs = toolArgs;
        }
    }
}
