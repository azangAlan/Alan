package com.qcby.agent.tool;

import com.qcby.agent.dto.ToolCallRequest;
import com.qcby.agent.dto.ToolDefinition;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.lang.reflect.Parameter;
import java.util.Map;
import java.util.concurrent.*;

/**
 * 工具执行器（带超时、重试、降级）
 *
 * 核心能力：
 *   1. 超时控制：每个工具有独立的超时时间（从 @Tool(timeout) 注解读取，默认 30 秒）
 *      超时后取消执行，返回降级提示，不让单个工具拖垮整个 Agent 流程
 *
 *   2. 自动重试：对网络类工具（HTTP 类别）失败时自动重试（默认 2 次）
 *      只重试可重试的异常（网络超时、连接失败），不重试参数错误等业务异常
 *
 *   3. 优雅降级：工具执行失败时，返回结构化的错误提示（而不是抛异常中断流程）
 *      让 LLM 能基于错误信息决定下一步（比如换一个搜索词、换一个 URL）
 *
 * 设计原则：
 *   - 工具失败不应该让整个 Agent 崩溃
 *   - 错误信息要可读，方便 LLM 理解并调整策略
 *   - 超时和重试参数可配置（通过 @Tool 注解）
 */
@Slf4j
@Component
public class ToolExecutor {

    @Autowired
    private ToolRegistry toolRegistry;

    @Autowired
    private ToolResultCache toolResultCache;

    private final ObjectMapper objectMapper = new ObjectMapper();

    /** 默认重试次数（仅对 HTTP 类工具生效） */
    private static final int DEFAULT_RETRY_COUNT = 2;

    /** 重试间隔（毫秒） */
    private static final long RETRY_DELAY_MS = 500;

    /** 线程池用于工具执行（带超时控制） */
    private final ExecutorService toolExecutorPool = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "tool-executor");
        t.setDaemon(true);
        return t;
    });

    public Object execute(ToolCallRequest request) throws Exception {
        String toolName = request.getToolName();
        Map<String, Object> arguments = request.getArguments();

        if (!toolRegistry.hasTool(toolName)) {
            throw new IllegalArgumentException("Tool not found: " + toolName);
        }

        ToolDefinition definition = toolRegistry.getTool(toolName);
        ToolMethod toolMethod = toolRegistry.getToolMethod(toolName);

        // 解析参数
        Parameter[] parameters = toolMethod.getMethod().getParameters();
        Object[] args = new Object[parameters.length];
        for (int i = 0; i < parameters.length; i++) {
            String paramName = parameters[i].getName();
            Object value = arguments.get(paramName);
            if (value != null) {
                args[i] = convertType(value, parameters[i].getType());
            } else if (parameters[i].getType().isPrimitive()) {
                throw new IllegalArgumentException("Missing required parameter: " + paramName);
            }
        }

        // 获取超时时间（从 ToolDefinition，默认 30 秒）
        int timeoutSeconds = (definition.getTimeoutSeconds() != null && definition.getTimeoutSeconds() > 0)
                ? definition.getTimeoutSeconds() : 30;

        // 判断是否需要重试（HTTP 类工具才重试）
        boolean shouldRetry = isHttpTool(definition);
        int maxAttempts = shouldRetry ? DEFAULT_RETRY_COUNT + 1 : 1;

        // 查询工具结果缓存（只读工具才查缓存）
        String cachedResult = toolResultCache.get(toolName, arguments);
        if (cachedResult != null) {
            log.info("Tool {} returned cached result (skip execution)", toolName);
            return cachedResult;
        }

        log.info("Executing tool: {} with args: {} (timeout={}s, retry={})",
                toolName, arguments, timeoutSeconds, shouldRetry);

        Exception lastException = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                Object result = executeWithTimeout(toolMethod, args, toolName, timeoutSeconds);
                log.info("Tool {} executed successfully (attempt {}/{})", toolName, attempt, maxAttempts);
                // 成功执行后写入缓存（只读工具才缓存）
                cacheResult(toolName, arguments, result);
                return result;
            } catch (TimeoutException e) {
                lastException = e;
                log.warn("Tool {} timed out (attempt {}/{}, {}s)", toolName, attempt, maxAttempts, timeoutSeconds);
                if (attempt < maxAttempts) {
                    Thread.sleep(RETRY_DELAY_MS * attempt); // 指数退避
                }
            } catch (ExecutionException e) {
                lastException = e;
                Throwable cause = e.getCause() != null ? e.getCause() : e;
                if (isRetryable(cause) && attempt < maxAttempts) {
                    log.warn("Tool {} failed with retryable error (attempt {}/{}): {}",
                            toolName, attempt, maxAttempts, cause.getMessage());
                    Thread.sleep(RETRY_DELAY_MS * attempt);
                } else {
                    log.error("Tool {} failed with non-retryable error: {}", toolName, cause.getMessage());
                    break;
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException("Tool execution interrupted", e);
            }
        }

        // 所有重试都失败，返回降级提示
        String errorMsg = lastException != null ? lastException.getMessage() : "unknown error";
        log.error("Tool {} failed after {} attempts: {}", toolName, maxAttempts, errorMsg);
        return buildFallbackMessage(toolName, arguments, lastException);
    }

    /**
     * 带超时控制执行工具
     */
    private Object executeWithTimeout(ToolMethod toolMethod, Object[] args, String toolName, int timeoutSeconds)
            throws Exception {
        Future<Object> future = toolExecutorPool.submit(() -> toolMethod.invoke(args));

        try {
            return future.get(timeoutSeconds, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            future.cancel(true);
            throw e;
        } catch (ExecutionException e) {
            throw e;
        }
    }

    /**
     * 执行成功后写入缓存（只读工具才缓存）
     */
    private void cacheResult(String toolName, Map<String, Object> args, Object result) {
        try {
            if (result != null) {
                toolResultCache.put(toolName, args, String.valueOf(result));
            }
        } catch (Exception e) {
            log.warn("Failed to cache tool result: {}", e.getMessage());
        }
    }

    /**
     * 判断是否为 HTTP 类工具（需要重试）
     */
    private boolean isHttpTool(ToolDefinition definition) {
        return definition.getCategory() != null
                && "HTTP".equalsIgnoreCase(definition.getCategory().name());
    }

    /**
     * 判断异常是否可重试
     *   可重试：网络超时、连接拒绝、DNS 解析失败、5xx 服务器错误
     *   不可重试：参数错误（IllegalArgumentException）、工具不存在、权限拒绝
     */
    private boolean isRetryable(Throwable cause) {
        if (cause == null) return false;
        String msg = cause.getMessage() != null ? cause.getMessage().toLowerCase() : "";

        // 可重试的网络异常
        if (cause instanceof java.net.SocketTimeoutException) return true;
        if (cause instanceof java.net.ConnectException) return true;
        if (cause instanceof java.net.UnknownHostException) return true;
        if (cause instanceof java.net.SocketException) return true;

        // 5xx 服务器错误可重试
        if (msg.contains("500") || msg.contains("502") || msg.contains("503") || msg.contains("504")) {
            return true;
        }
        if (msg.contains("timeout") || msg.contains("timed out")) return true;
        if (msg.contains("connection refused") || msg.contains("reset")) return true;

        // 不可重试：参数错误、工具不存在
        if (cause instanceof IllegalArgumentException) return false;
        if (msg.contains("not found") || msg.contains("invalid")) return false;

        return false;
    }

    /**
     * 构建降级提示（让 LLM 知道工具失败了，并给出建议）
     */
    private String buildFallbackMessage(String toolName, Map<String, Object> args, Exception e) {
        StringBuilder sb = new StringBuilder();
        sb.append("Tool '").append(toolName).append("' failed to execute");

        if (e != null) {
            String reason = e.getMessage();
            if (e instanceof TimeoutException) {
                sb.append(" due to timeout (the service may be slow or unreachable)");
            } else if (e instanceof ExecutionException && e.getCause() != null) {
                reason = e.getCause().getMessage();
                sb.append(" due to: ").append(reason != null ? reason : e.getCause().getClass().getSimpleName());
            } else {
                sb.append(" due to: ").append(reason != null ? reason : e.getClass().getSimpleName());
            }
        }
        sb.append(".\n\n");

        // 给 LLM 的建议
        sb.append("Suggestions:\n");
        if ("web_search".equals(toolName)) {
            sb.append("- Try a simpler or different search query\n");
            sb.append("- If this is a network issue, answer based on your existing knowledge\n");
        } else if ("fetch_url".equals(toolName)) {
            sb.append("- Try a different URL or use web_search to find alternative sources\n");
            sb.append("- The URL may be invalid or the site may be blocking automated requests\n");
        } else if ("check_url".equals(toolName)) {
            sb.append("- Assume the URL may not be accessible and proceed with other information\n");
        } else {
            sb.append("- Try a different approach or use another tool\n");
            sb.append("- If no alternative is available, answer based on existing knowledge\n");
        }

        return sb.toString();
    }

    private Object convertType(Object value, Class<?> targetType) {
        if (targetType.isInstance(value)) {
            return value;
        }
        if (targetType == String.class) {
            return String.valueOf(value);
        }
        if (targetType == Integer.class || targetType == int.class) {
            return Integer.parseInt(String.valueOf(value));
        }
        if (targetType == Long.class || targetType == long.class) {
            return Long.parseLong(String.valueOf(value));
        }
        if (targetType == Boolean.class || targetType == boolean.class) {
            return Boolean.parseBoolean(String.valueOf(value));
        }
        if (targetType == Double.class || targetType == double.class) {
            return Double.parseDouble(String.valueOf(value));
        }
        return value;
    }
}
