package com.qcby.agent.tool.tools;

import com.qcby.agent.enums.ToolCategory;
import com.qcby.agent.tool.Tool;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Scanner;

@Slf4j
@Component
public class WebTools {

    @Tool(name = "fetch_url", 
          description = "获取指定URL的网页内容",
          category = ToolCategory.HTTP)
    public String fetchUrl(String url) {
        try {
            HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(10000);
            
            Scanner scanner = new Scanner(conn.getInputStream(), "UTF-8");
            String content = scanner.useDelimiter("\\A").next();
            scanner.close();
            
            if (content.length() > 2000) {
                return content.substring(0, 2000) + "... (truncated)";
            }
            return content;
        } catch (Exception e) {
            return "Error fetching URL: " + e.getMessage();
        }
    }

    @Tool(name = "check_url", 
          description = "检查指定URL是否可访问",
          category = ToolCategory.HTTP)
    public String checkUrl(String url) {
        try {
            HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setRequestMethod("HEAD");
            conn.setConnectTimeout(5000);
            
            int code = conn.getResponseCode();
            return "URL " + url + " 返回状态码: " + code;
        } catch (Exception e) {
            return "URL " + url + " 无法访问: " + e.getMessage();
        }
    }
}
