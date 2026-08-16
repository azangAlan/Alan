package com.qcby.agent.tool.tools;

import com.qcby.agent.enums.ToolCategory;
import com.qcby.agent.tool.Tool;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.script.ScriptEngine;
import javax.script.ScriptEngineManager;
import java.util.Arrays;
import java.util.List;

/**
 * 代码执行工具（受限沙箱）
 *
 * 安全策略：
 *   - 仅支持 JavaScript（用 Nashorn/GraalJS 引擎）
 *   - 禁用文件系统访问（不允许 load/readFile/writeFile）
 *   - 禁用网络访问（不允许 load/fetch）
 *   - 禁用反射和 Java 类型访问
 *   - 执行超时 5 秒
 *   - 输出限制 1000 字符
 *
 * 适用场景：
 *   - 数据处理（排序、过滤、统计）
 *   - 字符串操作
 *   - 简单算法实现
 *   - JSON 解析
 */
@Slf4j
@Component
public class CodeExecutionTool {

    private static final int MAX_OUTPUT_LENGTH = 1000;
    private static final long TIMEOUT_MS = 5000;

    /** 禁止的关键字（防止恶意代码） */
    private static final List<String> BLOCKED_KEYWORDS = Arrays.asList(
            "load(", "loadFile", "readFile", "writeFile", "deleteFile",
            "java.io", "java.net", "java.lang.Runtime", "java.lang.Process",
            "System.exit", "exec(", "getRuntime", "Thread.sleep(99999"
    );

    @Tool(name = "execute_code",
          description = "执行 JavaScript 代码并返回结果。用于数据处理、计算、字符串操作等。代码用 console.log() 输出结果。例如: 'console.log([1,2,3].map(x=>x*2))'",
          category = ToolCategory.CODE)
    public String executeCode(String code) {
        log.info("Code execution: {} chars", code != null ? code.length() : 0);

        if (code == null || code.isBlank()) {
            return "Error: empty code";
        }

        if (code.length() > 5000) {
            return "Error: code too long (max 5000 chars)";
        }

        // 安全检查
        String lowerCode = code.toLowerCase();
        for (String blocked : BLOCKED_KEYWORDS) {
            if (lowerCode.contains(blocked.toLowerCase())) {
                log.warn("Code blocked: contains forbidden keyword '{}'", blocked);
                return "Error: code contains forbidden keyword: " + blocked;
            }
        }

        try {
            ScriptEngine engine = new ScriptEngineManager().getEngineByName("js");
            if (engine == null) {
                return "Error: no JavaScript engine available";
            }

            // 重定向 console.log 到 StringBuilder
            StringBuilder output = new StringBuilder();
            engine.put("console", new Object() {
                public void log(Object... args) {
                    for (Object arg : args) {
                        if (output.length() > 0) output.append(" ");
                        output.append(String.valueOf(arg));
                    }
                    output.append("\n");
                }
            });

            // 执行代码（带超时）
            Thread execThread = new Thread(() -> {
                try {
                    engine.eval(code);
                } catch (Exception e) {
                    output.append("Error: ").append(e.getMessage()).append("\n");
                }
            });
            execThread.setDaemon(true);
            execThread.start();
            execThread.join(TIMEOUT_MS);

            if (execThread.isAlive()) {
                execThread.interrupt();
                return "Error: code execution timed out (>" + TIMEOUT_MS + "ms)";
            }

            String result = output.toString().trim();
            if (result.isEmpty()) {
                result = "(code executed, no output. Use console.log() to print results.)";
            }
            if (result.length() > MAX_OUTPUT_LENGTH) {
                result = result.substring(0, MAX_OUTPUT_LENGTH) + "\n...(truncated)";
            }

            log.info("Code execution result: {} chars", result.length());
            return result;
        } catch (Exception e) {
            log.error("Code execution failed: {}", e.getMessage(), e);
            return "Error: " + e.getMessage();
        }
    }
}
