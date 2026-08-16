package com.qcby.agent.tool.tools;

import com.qcby.agent.enums.ToolCategory;
import com.qcby.agent.tool.Tool;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

@Slf4j
@Component
public class SystemTools {

    @Tool(name = "get_current_time", 
          description = "获取当前系统时间",
          category = ToolCategory.SYSTEM)
    public String getCurrentTime() {
        return LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
    }

    @Tool(name = "sleep", 
          description = "暂停执行指定毫秒数",
          category = ToolCategory.SYSTEM)
    public String sleep(Long milliseconds) {
        try {
            Thread.sleep(milliseconds);
            return "已暂停 " + milliseconds + " 毫秒";
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "暂停被中断";
        }
    }
}
