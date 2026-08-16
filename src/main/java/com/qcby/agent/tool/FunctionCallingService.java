package com.qcby.agent.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.qcby.agent.dto.ToolDefinition;
import com.qcby.agent.dto.ToolCallRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * 原生 Function Calling 服务
 *
 * 替代 ReAct 文本解析方案，使用 DeepSeek/OpenAI 原生 function calling API。
 *
 * 优势：
 *   1. LLM 在单次调用中决定是否调用工具（无需额外 ReAct 往返）
 *   2. 结构化 JSON 返回 tool_calls（不依赖文本解析，不会漏 Action）
 *   3. 支持并行工具调用（LLM 一次返回多个 tool_calls）
 *
 * 流程：
 *   1. 构建工具定义（OpenAI tools 格式）+ 系统提示 + 用户消息
 *   2. 调用 DeepSeek API（带 tools 参数）
 *   3. 检查返回的 message.tool_calls
 *      - 有 → 执行工具 → 把结果作为 role="tool" 消息发回 → 再次调用 LLM
 *      - 无 → LLM 直接给了答案，返回 content
 *   4. 循环最多 MAX_ITERATIONS 次
 */
@Slf4j
@Service
public class FunctionCallingService {

    @Autowired
    private ToolRegistry toolRegistry;

    @Autowired
    private ToolExecutor toolExecutor;

    @Value("${app.llm.deepseek.api-key:}")
    private String apiKey;

    @Value("${app.llm.deepseek.model-name:deepseek-chat}")
    private String defaultModel;

    @Value("${app.llm.deepseek.base-url:https://api.deepseek.com/v1}")
    private String baseUrl;

    @Value("${app.llm.dashscope.api-key:}")
    private String dashscopeApiKey;

    @Value("${app.llm.vision-model:qwen2.5-vl-72b-instruct}")
    private String visionModel;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .build();

    private final ObjectMapper mapper = new ObjectMapper();

    @Value("${app.agent.fc-max-iterations:5}")
    private int maxIterations;

    /**
     * 工具调用结果
     */
    public static class FunctionCallResult {
        /** 工具观察结果文本（用于后续 buildFinalPrompt） */
        public final String observations;
        /** LLM 的最终文本回答（如果 LLM 在工具循环中直接给出答案） */
        public final String finalAnswer;
        /** 是否调用了至少一个工具 */
        public final boolean toolsUsed;

        public FunctionCallResult(String observations, String finalAnswer, boolean toolsUsed) {
            this.observations = observations;
            this.finalAnswer = finalAnswer;
            this.toolsUsed = toolsUsed;
        }
    }

    /**
     * 事件回调接口（用于前端可视化）
     */
    public interface EventCallback {
        void onThought(String thought);
        void onToolCall(String toolName, String args);
        void onToolResult(String toolName, String result);
    }

    /**
     * 执行原生 Function Calling 循环（真流式版本 - 单次调用）
     * 
     * 核心改进：用【单次流式 API 调用】同时完成：
     *   1. 实时推送 delta.content 给前端（真流式）
     *   2. 同步检测 delta.tool_calls（判断是否需要调工具）
     * 
     * 之前的 Bug：先调非流式 API 判断工具调用，再调流式 API 获取答案 → 双重调用导致延迟
     * 现在：一次流式调用搞定，边收边推，同时检测 tool_calls
     *
     * @param userMessage 用户消息
     * @param ragContext  RAG 检索的上下文
     * @param model       LLM 模型名
     * @param conversationHistory 对话历史
     * @param imageBase64List 图片 base64（多模态）
     * @param eventCallback 事件回调（可视化）
     * @param tokenCallback token 级别的回调（可选）
     * @return 工具调用结果
     */
    public FunctionCallResult execute(String userMessage, String ragContext, String model,
                                       String conversationHistory, List<String> imageBase64List,
                                       EventCallback eventCallback,
                                       java.util.function.Consumer<String> tokenCallback) {
        boolean hasImages = imageBase64List != null && !imageBase64List.isEmpty();
        String modelName = (model == null || model.isBlank()) ? defaultModel : model;
        // 选择使用的 API 凭据和地址：Qwen 系列走 DashScope，DeepSeek 系列走 DeepSeek
        String useApiKey = apiKey;
        String useBaseUrl = baseUrl;
        if (modelName.startsWith("qwen")) {
            useApiKey = dashscopeApiKey;
            useBaseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1";
            log.info("Routing model {} to DashScope compatible endpoint", modelName);
        }
        if (hasImages) {
            // 有图片：选择一个真正支持视觉的模型
            String oldModel = modelName;
            boolean dashscopeReady = dashscopeApiKey != null && !dashscopeApiKey.isBlank();
            // 策略：优先使用配置的 vision-model（如果 DashScope key 可用），否则回落到 DeepSeek 原生模型
            if (dashscopeReady && visionModel != null && !visionModel.isBlank()) {
                modelName = visionModel;
                log.warn("Image: switching model {} -> {} (DashScope vision key available)", oldModel, modelName);
            } else {
                // DeepSeek 最新模型支持视觉输入，保持原模型或用推荐模型名
                // deepseek-chat / deepseek-vl2 支持多模态，deepseek-reasoner 为纯文本推理模型
                // 不做强制切换，保持用户选择的模型即可
                log.info("Image: keeping model {} (DeepSeek native multimodal, DashScope key={})",
                        modelName, dashscopeReady ? "OK" : "not-configured");
            }
            if (eventCallback != null) {
                eventCallback.onThought("已识别图片，切换至多模态视觉模型分析...");
            }
            // 模型 -> 提供商路由
            if (modelName.startsWith("qwen")) {
                useApiKey = dashscopeApiKey;
                useBaseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1";
                log.info("Vision model routing to DashScope: model={}, baseUrl={}", modelName, useBaseUrl);
            } else {
                useApiKey = apiKey;
                useBaseUrl = baseUrl;
                log.info("Vision model routing to DeepSeek (native): model={}, baseUrl={}", modelName, useBaseUrl);
            }
            // 如果用户没有输入实际问题（只显示"附件: xxx"），补一个默认指令
            if (userMessage == null || userMessage.isBlank()
                    || userMessage.matches("\\s*[🖼️📎📄].*")  // 仅 emoji 开头
                    || userMessage.length() < 8) {
                userMessage = "请详细描述并分析这张图片中的所有内容，包括文字、结构、布局和关键信息。";
                log.info("Image analysis: added default prompt because user message was empty/minimal");
            }
        } else if (eventCallback != null) {
            eventCallback.onThought("正在理解问题...");
        }
        List<ObjectNode> messages = new ArrayList<>();

        // 1. 构建 system prompt
        String systemPrompt = buildSystemPrompt(ragContext);
        messages.add(mapper.createObjectNode()
                .put("role", "system")
                .put("content", systemPrompt));

        // 1.5 注入对话历史
        if (conversationHistory != null && !conversationHistory.isBlank()) {
            String[] lines = conversationHistory.split("\n");
            for (String line : lines) {
                line = line.trim();
                if (line.startsWith("user:")) {
                    messages.add(mapper.createObjectNode()
                            .put("role", "user")
                            .put("content", line.substring("user:".length()).trim()));
                } else if (line.startsWith("assistant:")) {
                    messages.add(mapper.createObjectNode()
                            .put("role", "assistant")
                            .put("content", line.substring("assistant:".length()).trim()));
                }
            }
            log.debug("Injected {} history messages into function calling", messages.size() - 1);
        }

        // 2. 构建 user message（当前问题）
        ObjectNode userMsg = mapper.createObjectNode();
        userMsg.put("role", "user");
        if (imageBase64List != null && !imageBase64List.isEmpty()) {
            ArrayNode contentArray = mapper.createArrayNode();
            contentArray.add(mapper.createObjectNode()
                    .put("type", "text")
                    .put("text", userMessage));
            for (String imgDataUrl : imageBase64List) {
                ObjectNode imgObj = mapper.createObjectNode();
                imgObj.put("type", "image_url");
                imgObj.put("image_url", mapper.createObjectNode().put("url", imgDataUrl));
                contentArray.add(imgObj);
            }
            userMsg.set("content", contentArray);
            log.info("User message includes {} image(s) as multimodal content", imageBase64List.size());
        } else {
            userMsg.put("content", userMessage);
        }
        messages.add(userMsg);

        final String effectiveApiKey = useApiKey;
        final String effectiveBaseUrl = useBaseUrl;

        // 3. 构建工具定义（图片分析不需要工具，直接纯视觉回答）
        ArrayNode tools = buildToolsDefinition();
        if (!hasImages && tools.isEmpty()) {
            log.warn("No tools registered, skipping function calling");
            return new FunctionCallResult("", null, false);
        }

        StringBuilder observations = new StringBuilder();
        boolean toolsUsed = false;

        try {
            // ★ 图片分析快捷路径：跳过工具循环，直接流式获取视觉模型回答
            if (hasImages) {
                log.info("Vision path: single streaming call to vision model {} (no tools)", modelName);
                if (eventCallback != null) {
                    eventCallback.onThought("👁️ 正在识别图片内容...");
                }
                // 三级回落：1) DashScope 主视觉模型 → 2) DashScope 次选视觉模型 → 3) DeepSeek 原生视觉模型
                StreamCallResult streamResult = callApiSingleStream(
                        modelName, messages, null, tokenCallback,
                        effectiveApiKey, effectiveBaseUrl);
                // 第二路由：DashScope 主模型 403（该模型未开通），尝试 DashScope 内另一个视觉模型 qwen2.5-vl-7b
                if (streamResult == null && modelName.startsWith("qwen")
                        && (dashscopeApiKey != null && !dashscopeApiKey.isBlank())) {
                    String fallbackDashModel = "qwen-vl-plus";
                    String dashUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1";
                    log.warn("DashScope primary {} 403, fallback within DashScope to {}", modelName, fallbackDashModel);
                    if (eventCallback != null) {
                        eventCallback.onThought("🔄 DashScope 主视觉模型无权限，切换 qwen-vl-plus 重试...");
                    }
                    streamResult = callApiSingleStream(
                            fallbackDashModel, messages, null, tokenCallback,
                            dashscopeApiKey, dashUrl);
                    if (streamResult != null) modelName = fallbackDashModel;
                }
                // 第三路由：DashScope 还是不行，回落 DeepSeek 真正的视觉模型（deepseek-vl2），
                // 注意：deepseek-v4-pro 纯文本模型不支持 image_url 字段，必须换 deepseek-vl 系列
                if (streamResult == null && (apiKey != null && !apiKey.isBlank())) {
                    String dsVisionModel = "deepseek-vl2";
                    log.warn("DashScope vision failed entirely, FALLING BACK to DeepSeek vision model: {}", dsVisionModel);
                    if (eventCallback != null) {
                        eventCallback.onThought("🔄 切换 DeepSeek 视觉模型 deepseek-vl2 重试...");
                    }
                    modelName = dsVisionModel;
                    streamResult = callApiSingleStream(
                            modelName, messages, null, tokenCallback,
                            apiKey, baseUrl);
                }
                if (streamResult == null) {
                    String err = "图片分析失败：已依次尝试 [DashScope qwen-vl] → [DashScope qwen-vl-7b] → [DeepSeek deepseek-vl2] 三条路由，均未返回有效响应。请检查对应 API Key 对应模型权限与网络。";
                    log.error(err);
                    if (tokenCallback != null) tokenCallback.accept(err);
                    return new FunctionCallResult("", err, false);
                }
                log.info("Vision analysis complete, streamed {} chars", streamResult.fullContent == null ? 0 : streamResult.fullContent.length());
                return new FunctionCallResult("", streamResult.fullContent, false);
            }

            for (int iteration = 0; iteration < maxIterations; iteration++) {
                log.info("Function calling iteration {}", iteration + 1);

                // ★ 关键优化：只在真正有意义的节点推 thought，每轮最多 1 条
                if (eventCallback != null) {
                    if (iteration == 0) {
                        eventCallback.onThought("🧠 正在分析问题...");
                    }
                }

                // ★ 核心：单次流式 API 调用，同时处理 tool_calls 检测和 content 输出
                StreamCallResult streamResult = callApiSingleStream(
                        modelName, messages, tools, tokenCallback,
                        effectiveApiKey, effectiveBaseUrl);

                if (streamResult == null) {
                    log.error("DeepSeek API returned null response at iteration {}", iteration + 1);
                    // ★ 关键修复：如果工具已经返回了数据，直接用工具结果组装答案，不再走 reflection
                    if (toolsUsed && observations.length() > 0) {
                        String quickAnswer = composeAnswerFromObservations(userMessage, observations.toString());
                        log.info("LLM failed but tool results available, composing direct answer ({} chars)", quickAnswer.length());
                        // 流式推送组装的答案
                        if (tokenCallback != null) {
                            for (int i = 0; i < quickAnswer.length(); i++) {
                                tokenCallback.accept(String.valueOf(quickAnswer.charAt(i)));
                            }
                        }
                        return new FunctionCallResult(observations.toString(), quickAnswer, true);
                    }
                    if (eventCallback != null) {
                        eventCallback.onThought("❌ 模型请求失败，尝试生成回答...");
                    }
                    break;
                }

                // ★ 如果没有工具调用，content 已经通过 tokenCallback 实时推送了
                if (!streamResult.hasToolCalls) {
                    log.info("Function calling: LLM returned final answer (no tool calls), already streamed");
                    return new FunctionCallResult(observations.toString(), streamResult.fullContent, toolsUsed);
                }

                // ★ 有工具调用：从流式结果中提取 tool_calls
                List<ToolCallInfo> toolCalls = streamResult.toolCalls;
                if (toolCalls == null || toolCalls.isEmpty()) {
                    log.warn("Tool calls list empty but hasToolCalls=true, falling back");
                    return new FunctionCallResult(observations.toString(), streamResult.fullContent, toolsUsed);
                }

                log.info("Detected {} tool call(s) from stream", toolCalls.size());
                // ★ 去掉"检测到工具调用，准备执行"这种过渡语，合并到工具调用事件本身
                // 工具调用事件 onToolCall 已经是关键节点，不再额外推 thought

                // 把 assistant 消息加入历史
                ObjectNode assistantMsg = mapper.createObjectNode();
                assistantMsg.put("role", "assistant");
                if (streamResult.fullContent != null && !streamResult.fullContent.isEmpty()) {
                    assistantMsg.put("content", streamResult.fullContent);
                } else {
                    assistantMsg.putNull("content");
                }
                // 构建 tool_calls JSON
                ArrayNode tcArray = mapper.createArrayNode();
                for (ToolCallInfo tc : toolCalls) {
                    ObjectNode tcNode = mapper.createObjectNode();
                    tcNode.put("id", tc.id);
                    ObjectNode funcNode = mapper.createObjectNode();
                    funcNode.put("name", tc.name);
                    funcNode.put("arguments", tc.arguments);
                    tcNode.set("function", funcNode);
                    tcArray.add(tcNode);
                }
                assistantMsg.set("tool_calls", tcArray);
                messages.add(assistantMsg);

                // 执行工具调用（并行）
                int callCount = toolCalls.size();
                log.info("Executing {} tool call(s) in parallel", callCount);

                List<ToolCallInput> inputs = new ArrayList<>();
                for (ToolCallInfo tc : toolCalls) {
                    inputs.add(new ToolCallInput(tc.id, tc.name, tc.arguments));
                    log.info("Tool call: {} with args: {}", tc.name, tc.arguments);
                    if (eventCallback != null) {
                        eventCallback.onToolCall(tc.name, tc.arguments);
                    }
                }

                // 并行执行所有工具调用
                List<CompletableFuture<ToolCallOutput>> futures = new ArrayList<>();
                for (ToolCallInput input : inputs) {
                    CompletableFuture<ToolCallOutput> f = CompletableFuture.supplyAsync(() -> {
                        try {
                            @SuppressWarnings("unchecked")
                            Map<String, Object> args = mapper.readValue(input.argsJson, Map.class);
                            ToolCallRequest req = new ToolCallRequest();
                            req.setToolName(input.toolName);
                            req.setArguments(args);
                            Object resultObj = toolExecutor.execute(req);
                            return new ToolCallOutput(input, String.valueOf(resultObj), null);
                        } catch (Exception e) {
                            log.error("Tool execution failed: {}", e.getMessage(), e);
                            return new ToolCallOutput(input, null, e.getMessage());
                        }
                    });
                    futures.add(f);
                }

                // 等待所有工具执行完成
                List<ToolCallOutput> outputs = new ArrayList<>();
                for (CompletableFuture<ToolCallOutput> f : futures) {
                    try {
                        outputs.add(f.get());
                    } catch (Exception e) {
                        log.error("Failed to get tool result: {}", e.getMessage());
                    }
                }

                // ★ 天气工具降级：若 get_weather 返回 city not found → 自动调 web_search 搜索该地名天气
                if (userMessage != null) {
                    List<ToolCallOutput> extraOutputs = new ArrayList<>();
                    for (ToolCallOutput output : outputs) {
                        String r = output.error != null ? "Error: " + output.error : output.result;
                        if ("get_weather".equals(output.input.toolName)
                                && r.contains("city")
                                && (r.contains("not found") || r.contains("Error"))) {
                            // 提取 city 参数
                            try {
                                @SuppressWarnings("unchecked")
                                Map<String, Object> args = mapper.readValue(output.input.argsJson, Map.class);
                                String cityName = (args != null && args.containsKey("city")) ? String.valueOf(args.get("city")) : "unknown";
                                String query = userMessage.contains("天气") ? userMessage : cityName + " 天气预报";
                                log.info("Weather failed for '{}', fallback to web_search: {}", cityName, query);
                                try {
                                    ToolCallRequest req = new ToolCallRequest();
                                    req.setToolName("web_search");
                                    req.setArguments(Map.of("query", query));
                                    Object searchObj = toolExecutor.execute(req);
                                    String searchResult = searchObj == null ? "" : String.valueOf(searchObj);
                                    log.info("Weather fallback web_search returned {} chars", searchResult.length());
                                    if (eventCallback != null) {
                                        eventCallback.onToolCall("web_search (天气降级)",
                                                "{\"query\":\"" + query + "\"}");
                                        eventCallback.onToolResult("web_search", searchResult);
                                    }
                                    extraOutputs.add(new ToolCallOutput(
                                            new ToolCallInput("fallback", "web_search",
                                                    "{\"query\":\"" + query + "\"}"),
                                            searchResult, null));
                                } catch (Exception ex) {
                                    log.warn("Weather fallback web_search failed: {}", ex.getMessage());
                                }
                            } catch (Exception ignore) {}
                        }
                    }
                    // 将降级结果追加到 observations / messages / outputs
                    if (!extraOutputs.isEmpty()) {
                        outputs.addAll(extraOutputs);
                        for (ToolCallOutput eo : extraOutputs) {
                            observations.append("Observation (").append(eo.input.toolName).append("): ")
                                        .append(eo.result).append("\n\n");
                            ObjectNode toolResultMsg = mapper.createObjectNode();
                            toolResultMsg.put("role", "tool");
                            toolResultMsg.put("tool_call_id", eo.input.toolCallId);
                            String r = eo.result;
                            if (r.length() > 3000) r = r.substring(0, 3000) + "...(truncated)";
                            toolResultMsg.put("content", r);
                            messages.add(toolResultMsg);
                        }
                    }
                }

                // 按原顺序把工具结果加入 messages
                for (ToolCallOutput output : outputs) {
                    String result;
                    if (output.error != null) {
                        result = "Error: " + output.error;
                    } else {
                        result = output.result;
                    }

                    if (result.length() > 3000) {
                        result = result.substring(0, 3000) + "...(truncated)";
                    }

                    log.info("Tool result: {}", result.substring(0, Math.min(result.length(), 200)));
                    if (eventCallback != null) {
                        eventCallback.onToolResult(output.input.toolName, result);
                    }

                    ObjectNode toolResultMsg = mapper.createObjectNode();
                    toolResultMsg.put("role", "tool");
                    toolResultMsg.put("tool_call_id", output.input.toolCallId);
                    toolResultMsg.put("content", result);
                    messages.add(toolResultMsg);

                    observations.append("Observation (").append(output.input.toolName).append("): ")
                               .append(result).append("\n\n");
                    toolsUsed = true;
                }
            }

            log.warn("Function calling reached max iterations ({})", maxIterations);
            return new FunctionCallResult(observations.toString(), null, toolsUsed);

        } catch (Exception e) {
            log.error("Function calling failed: {}", e.getMessage(), e);
            return new FunctionCallResult(observations.toString(), null, toolsUsed);
        }
    }

    /**
     * 流式调用结果（单次 API 调用同时返回 content 和 tool_calls）
     */
    private static class StreamCallResult {
        final String fullContent;           // 累积的 content（已通过 tokenCallback 推送过）
        final List<ToolCallInfo> toolCalls; // 检测到的工具调用列表
        final boolean hasToolCalls;         // 是否有工具调用

        StreamCallResult(String fullContent, List<ToolCallInfo> toolCalls, boolean hasToolCalls) {
            this.fullContent = fullContent;
            this.toolCalls = toolCalls;
            this.hasToolCalls = hasToolCalls;
        }
    }

    /**
     * 从流式响应中解析出的单个工具调用信息
     */
    private static class ToolCallInfo {
        final String id;
        final String name;
        final String arguments;  // 完整的 JSON 参数字符串

        ToolCallInfo(String id, String name, String arguments) {
            this.id = id;
            this.name = name;
            this.arguments = arguments;
        }
    }

    /**
     * 当 LLM 调用失败但工具已返回数据时，直接从工具结果组装自然语言答案。
     * 避免再次调用 LLM（节省 10-20 秒）。
     */
    private String composeAnswerFromObservations(String userMessage, String observations) {
        if (observations.contains("Weather for")) {
            return formatWeatherFromObservation(observations);
        }
        // ★ 降级路径：如果有 web_search 的天气搜索结果，直接返回
        if (observations.contains("web_search") && userMessage != null && userMessage.contains("天气")) {
            return formatFallbackWeatherFromSearch(observations, userMessage);
        }
        String obs = observations.replace("Observation (", "[").replace("): ", "]: ");
        return "根据工具查询结果：\n\n" + obs.trim();
    }

    /**
     * 从 web_search 降级结果中提取天气答案
     */
    private String formatFallbackWeatherFromSearch(String observations, String userMessage) {
        StringBuilder sb = new StringBuilder();
        sb.append("根据网络搜索结果：\n\n");
        // 找到 web_search 的内容块
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("Observation \\(web_search\\):\\s*([\\s\\S]*?)(?=Observation \\(|\\z)").matcher(observations);
        if (m.find()) {
            String content = m.group(1).trim();
            // 截取前 800 字符
            if (content.length() > 800) content = content.substring(0, 800) + "...";
            sb.append(content);
        } else {
            // 正则没匹配到时直接返回
            String obs = observations.replace("Observation (", "[").replace("): ", "]: ");
            sb.append(obs.trim(), 0, Math.min(1500, obs.trim().length()));
        }
        return sb.toString();
    }

    /**
     * 从 wttr.in 天气数据中提取关键信息，组装自然语言回答
     */
    private String formatWeatherFromObservation(String obs) {
        StringBuilder sb = new StringBuilder();
        sb.append("根据天气查询结果：\n\n");
        java.util.regex.Matcher m;
        m = java.util.regex.Pattern.compile("Weather for ([^,]+),").matcher(obs);
        if (m.find()) sb.append("城市：").append(m.group(1)).append("\n");
        m = java.util.regex.Pattern.compile("Temperature:\\s*([\\d.]+°C)").matcher(obs);
        if (m.find()) sb.append("温度：").append(m.group(1)).append("\n");
        m = java.util.regex.Pattern.compile("Feels like:\\s*([\\d.]+°C)").matcher(obs);
        if (m.find()) sb.append("体感温度：").append(m.group(1)).append("\n");
        m = java.util.regex.Pattern.compile("Condition:\\s*([^\\n-]+)").matcher(obs);
        if (m.find()) sb.append("天气状况：").append(m.group(1).trim()).append("\n");
        m = java.util.regex.Pattern.compile("Humidity:\\s*(\\d+%)").matcher(obs);
        if (m.find()) sb.append("湿度：").append(m.group(1)).append("\n");
        m = java.util.regex.Pattern.compile("Wind:\\s*([^\\n]+)").matcher(obs);
        if (m.find()) sb.append("风速：").append(m.group(1).trim()).append("\n");
        sb.append("\n希望对你有帮助！");
        return sb.toString();
    }

    /**
     * 构建系统提示词（中文）
     */
    private String buildSystemPrompt(String ragContext) {
        StringBuilder sb = new StringBuilder();
        sb.append("你是一个智能 Agent。 ");
        sb.append("当需要实时信息或外部数据时，请使用提供的工具。 ");
        sb.append("如果你已经有足够的信息来回答，请直接回答，不要调用任何工具。\n\n");

        if (ragContext != null && !ragContext.isBlank()) {
            sb.append("知识库内容:\n").append(ragContext).append("\n\n");
        }

        sb.append("使用说明:\n");
        sb.append("- 仅在真正需要外部/实时数据时才调用工具。\n");
        sb.append("- 收到工具结果后，综合信息给出有用的回答。\n");
        sb.append("- 请使用与用户问题相同的语言回答。\n");
        return sb.toString();
    }

    /**
     * 构建 OpenAI tools 格式的工具定义
     * 格式：[{ "type": "function", "function": { "name", "description", "parameters": { "type":"object", "properties": {...}, "required": [...] } } }]
     */
    private ArrayNode buildToolsDefinition() {
        ArrayNode tools = mapper.createArrayNode();
        for (ToolDefinition def : toolRegistry.getAllTools()) {
            ObjectNode tool = mapper.createObjectNode();
            tool.put("type", "function");

            ObjectNode function = mapper.createObjectNode();
            function.put("name", def.getName());
            function.put("description", def.getDescription() != null ? def.getDescription() : "");

            // 构建 parameters schema
            ObjectNode parameters = mapper.createObjectNode();
            parameters.put("type", "object");

            ObjectNode properties = mapper.createObjectNode();
            ArrayNode required = mapper.createArrayNode();

            if (def.getParameters() != null) {
                for (ToolDefinition.ToolParameter param : def.getParameters()) {
                    ObjectNode prop = mapper.createObjectNode();
                    // 映射 Java 类型到 JSON Schema 类型
                    String jsonType = mapTypeToJsonSchema(param.getType());
                    prop.put("type", jsonType);
                    if (param.getDescription() != null && !param.getDescription().equals("null")) {
                        prop.put("description", param.getDescription());
                    }
                    properties.set(param.getName(), prop);

                    if (Boolean.TRUE.equals(param.getRequired())) {
                        required.add(param.getName());
                    }
                }
            }
            parameters.set("properties", properties);
            if (!required.isEmpty()) {
                parameters.set("required", required);
            }
            function.set("parameters", parameters);

            tool.set("function", function);
            tools.add(tool);
        }
        return tools;
    }

    /**
     * Java 类型映射到 JSON Schema 类型
     */
    private String mapTypeToJsonSchema(String javaType) {
        if (javaType == null) return "string";
        return switch (javaType) {
            case "String" -> "string";
            case "Integer", "int", "Long", "long" -> "integer";
            case "Double", "double", "Float", "float" -> "number";
            case "Boolean", "boolean" -> "boolean";
            default -> "string";
        };
    }

    /**
     * 【核心方法】单次流式 API 调用，同时处理 tool_calls 检测和 content 输出
     * 
     * 工作原理：
     * 1. 用 stream: true 发送请求
     * 2. 逐行读取 SSE 响应
     * 3. 同时提取：
     *    - delta.content → 实时推送给 tokenCallback（前端真流式）
     *    - delta.tool_calls → 累积解析，判断是否有工具调用
     * 4. 流式完成后返回 StreamCallResult（包含完整 content + 检测到的 tool_calls）
     * 
     * 优势：
     * - 只有一次 API 调用（之前是两次：先非流式检测工具，再流式获取答案）
     * - content 真正实现边收边推
     * - 同步检测 tool_calls，无需等待完整响应
     */
    private StreamCallResult callApiSingleStream(String model, List<ObjectNode> messages,
                                                   ArrayNode tools,
                                                   java.util.function.Consumer<String> tokenCallback,
                                                   String apiKeyStr, String baseUrlStr) {
        try {
            ObjectNode requestBody = mapper.createObjectNode();
            requestBody.put("model", model);
            requestBody.put("stream", true);

            ArrayNode messagesArray = mapper.createArrayNode();
            for (ObjectNode msg : messages) {
                messagesArray.add(msg);
            }
            requestBody.set("messages", messagesArray);
            if (tools != null && !tools.isEmpty()) {
                requestBody.set("tools", tools);
                requestBody.put("tool_choice", "auto");
            }

            String url = baseUrlStr.endsWith("/v1") ? baseUrlStr + "/chat/completions" : baseUrlStr + "/v1/chat/completions";

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("Authorization", "Bearer " + apiKeyStr)
                    .header("Content-Type", "application/json")
                    .timeout(Duration.ofSeconds(120))
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(requestBody)))
                    .build();

            log.info("Calling SINGLE STREAMING API: url={}, model={}, tools={}",
                    baseUrlStr, model, (tools == null ? 0 : tools.size()));

            StringBuilder fullContent = new StringBuilder();
            // 工具调用累积器：按 index 存储每个 tool call 的信息
            // 因为流式响应中 tool_calls 的 name 和 arguments 是分片到达的
            Map<Integer, ToolCallAccumulator> tcAccumulators = new HashMap<>();
            boolean hasToolCalls = false;

            HttpResponse<java.io.InputStream> response = httpClient.send(
                    request, HttpResponse.BodyHandlers.ofInputStream());

            if (response.statusCode() != 200) {
                String errBody = "";
                try { errBody = new String(response.body().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8); }
                catch (Exception ignore) {}
                log.error("Streaming API error: status={}, url={}, body={}", response.statusCode(), baseUrlStr, errBody);
                return null;
            }

            try (java.io.InputStream is = response.body();
                 java.io.BufferedReader reader = new java.io.BufferedReader(
                         new java.io.InputStreamReader(is, java.nio.charset.StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line == null || line.isBlank()) continue;
                    if (!line.startsWith("data:")) continue;
                    String raw = line.substring(5).trim();
                    if ("[DONE]".equals(raw)) break;
                    if (raw.isEmpty()) continue;

                    try {
                        JsonNode evt = mapper.readTree(raw);
                        JsonNode choices = evt.path("choices");
                        if (!choices.isArray() || choices.isEmpty()) continue;

                        JsonNode choice = choices.get(0);
                        JsonNode delta = choice.path("delta");

                        // 1. 处理 content（实时推送）
                        String content = delta.path("content").asText("");
                        if (content != null && !content.isEmpty()) {
                            fullContent.append(content);
                            if (tokenCallback != null) {
                                tokenCallback.accept(content);
                            }
                        }

                        // 2. 处理 tool_calls（累积解析）
                        JsonNode toolCallsNode = delta.path("tool_calls");
                        if (toolCallsNode.isArray() && !toolCallsNode.isEmpty()) {
                            hasToolCalls = true;
                            for (JsonNode tcDelta : toolCallsNode) {
                                int index = tcDelta.path("index").asInt(0);
                                ToolCallAccumulator accum = tcAccumulators.computeIfAbsent(
                                        index, k -> new ToolCallAccumulator());

                                // 累积 id
                                String tcId = tcDelta.path("id").asText("");
                                if (tcId != null && !tcId.isEmpty()) {
                                    accum.id = tcId;
                                }

                                // 累积 function name
                                JsonNode func = tcDelta.path("function");
                                if (func != null && !func.isMissingNode()) {
                                    String funcName = func.path("name").asText("");
                                    if (funcName != null && !funcName.isEmpty()) {
                                        accum.name = funcName;
                                    }
                                    // 累积 arguments（JSON 字符串，分片到达）
                                    String funcArgs = func.path("arguments").asText("");
                                    if (funcArgs != null && !funcArgs.isEmpty()) {
                                        accum.arguments.append(funcArgs);
                                    }
                                }
                            }
                        }

                        // 3. 检查 finish_reason
                        String finishReason = choice.path("finish_reason").asText("");
                        if ("tool_calls".equals(finishReason)) {
                            log.info("Stream finished with reason: tool_calls");
                        }
                    } catch (Exception pe) {
                        log.debug("Parse SSE line failed: {}", raw);
                    }
                }
            }

            // 构建最终的 tool_calls 列表
            List<ToolCallInfo> toolCallList = new ArrayList<>();
            if (hasToolCalls && !tcAccumulators.isEmpty()) {
                for (Map.Entry<Integer, ToolCallAccumulator> entry : tcAccumulators.entrySet()) {
                    ToolCallAccumulator acc = entry.getValue();
                    String argsStr = acc.arguments.toString();
                    // 尝试解析 arguments JSON，验证完整性
                    try {
                        if (!argsStr.isEmpty()) {
                            mapper.readTree(argsStr); // 验证是否为有效 JSON
                        }
                    } catch (Exception e) {
                        log.warn("Tool call arguments JSON parse failed, raw: {}", argsStr);
                    }
                    toolCallList.add(new ToolCallInfo(acc.id, acc.name, argsStr));
                }
                log.info("Stream detected {} tool calls", toolCallList.size());
            }

            log.info("Stream finished: {} chars content, {} tool calls detected",
                    fullContent.length(), toolCallList.size());

            return new StreamCallResult(fullContent.toString(), toolCallList, hasToolCalls);

        } catch (Exception e) {
            log.error("callApiSingleStream failed (baseUrl={})", baseUrlStr, e);
            return null;
        }
    }

    /**
     * 工具调用累积器（用于流式解析 tool_calls 分片）
     * 
     * 流式响应中，每个 tool call 的字段是分片到达的：
     * - id: 通常完整到达
     * - function.name: 通常完整到达
     * - function.arguments: JSON 字符串被拆成多个分片
     */
    private static class ToolCallAccumulator {
        String id = "";
        String name = "";
        StringBuilder arguments = new StringBuilder();
    }

    /** 工具调用输入（用于并行执行） */
    private static class ToolCallInput {
        final String toolCallId;
        final String toolName;
        final String argsJson;
        ToolCallInput(String toolCallId, String toolName, String argsJson) {
            this.toolCallId = toolCallId;
            this.toolName = toolName;
            this.argsJson = argsJson;
        }
    }

    /** 工具调用输出（用于并行执行） */
    private static class ToolCallOutput {
        final ToolCallInput input;
        final String result;   // 成功时的结果（error 为 null）
        final String error;     // 失败时的错误信息（result 为 null）
        ToolCallOutput(ToolCallInput input, String result, String error) {
            this.input = input;
            this.result = result;
            this.error = error;
        }
    }
}
