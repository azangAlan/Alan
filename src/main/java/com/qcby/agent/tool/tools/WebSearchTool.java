package com.qcby.agent.tool.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qcby.agent.enums.ToolCategory;
import com.qcby.agent.tool.Tool;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 联网搜索工具
 *
 * 搜索源优先级（适配国内网络环境 + 工业级要求）：
 *   1. Tavily API（优先）—— 专为 AI Agent 设计的结构化搜索 API
 *      - 返回 JSON：{ answer, results: [{title, url, content, score}] }
 *      - 需要 API key（免费 1000 次/月，https://tavily.com 注册）
 *      - 质量最高，最适合 Agent 使用
 *
 *   2. Bing HTML 解析（fallback）—— 当未配置 Tavily key 时自动降级
 *      - 请求 cn.bing.com 搜索页 + 正则解析 HTML
 *      - 无需 API key，但结果质量不如 Tavily
 *      - 适配国内网络（cn.bing.com 可访问）
 *
 * 使用场景：
 *   用户问 "最新的 xxx" → Agent 调用 web_search → 获取搜索结果 → 结合结果回答
 */
@Slf4j
@Component
public class WebSearchTool {

    @Value("${app.search.tavily.api-key:}")
    private String tavilyApiKey;

    @Value("${app.search.tavily.base-url:https://api.tavily.com}")
    private String tavilyBaseUrl;

    @Value("${app.search.tavily.max-results:5}")
    private int tavilyMaxResults;

    private final HttpClient httpClient;

    private final ObjectMapper objectMapper = new ObjectMapper();

    public WebSearchTool() {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    /**
     * 搜索互联网获取信息
     *
     * @param query 搜索关键词
     * @return 搜索结果文本
     */
    @Tool(name = "web_search",
          description = "Search the internet for current information. Use this when you need to find real-time data, news, weather, or any information you don't already know.",
          category = ToolCategory.HTTP)
    public String webSearch(String query) {
        log.info("Web search: query='{}'", query);

        // 1. 优先使用 Tavily API（结构化 JSON 返回，质量最高）
        if (tavilyApiKey != null && !tavilyApiKey.isBlank()) {
            String tavilyResult = searchTavily(query);
            if (tavilyResult != null && !tavilyResult.isBlank()) {
                log.info("Tavily search returned results for: {}", query);
                return tavilyResult;
            }
            log.warn("Tavily search failed, falling back to Bing");
        } else {
            log.debug("Tavily API key not configured, using Bing fallback");
        }

        // 2. 降级到 Bing HTML 解析
        String bingResult = searchBing(query);
        if (bingResult != null && !bingResult.isBlank()) {
            log.info("Bing search returned results for: {}", query);
            return bingResult;
        }

        return "No search results found for: " + query + ". The search service may be temporarily unavailable.";
    }

    /**
     * Tavily 搜索 API
     *
     * 请求：POST https://api.tavily.com/search
     *   { "api_key": "tvly-xxx", "query": "...", "search_depth": "basic", "include_answer": true, "max_results": 5 }
     *
     * 响应：
     *   { "answer": "直接答案（可选）", "results": [{ "title", "url", "content", "score" }] }
     */
    private String searchTavily(String query) {
        try {
            String url = tavilyBaseUrl + "/search";

            // 构建请求体
            var requestBody = objectMapper.createObjectNode();
            requestBody.put("api_key", tavilyApiKey);
            requestBody.put("query", query);
            requestBody.put("search_depth", "basic");
            requestBody.put("include_answer", true);
            requestBody.put("max_results", tavilyMaxResults);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .timeout(Duration.ofSeconds(15))
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(requestBody)))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            log.debug("Tavily response status: {}, body length: {}", response.statusCode(), response.body() != null ? response.body().length() : 0);

            if (response.statusCode() != 200) {
                log.warn("Tavily API error: status={}, body={}", response.statusCode(),
                        response.body() != null ? response.body().substring(0, Math.min(response.body().length(), 200)) : "null");
                return null;
            }

            JsonNode root = objectMapper.readTree(response.body());

            // 解析直接答案（Tavily 会生成一个摘要答案）
            String answer = root.path("answer").asText("");

            // 解析搜索结果列表
            JsonNode results = root.path("results");
            if (!results.isArray() || results.isEmpty()) {
                log.warn("Tavily returned no results for: {}", query);
                return null;
            }

            StringBuilder sb = new StringBuilder();
            sb.append("Web search results for '").append(query).append("':\n\n");

            // 如果有直接答案，放在最前面
            if (!answer.isBlank()) {
                sb.append("Summary: ").append(answer).append("\n\n");
            }

            int idx = 0;
            for (JsonNode result : results) {
                idx++;
                String title = result.path("title").asText("(no title)");
                String content = result.path("content").asText("");
                String resultUrl = result.path("url").asText("");
                double score = result.path("score").asDouble(0.0);

                sb.append(idx).append(". ").append(title).append("\n");
                if (!content.isEmpty()) {
                    // 截断过长的 content
                    String snippet = content.length() > 300 ? content.substring(0, 300) + "..." : content;
                    sb.append("   ").append(snippet).append("\n");
                }
                if (!resultUrl.isEmpty()) {
                    sb.append("   URL: ").append(resultUrl).append("\n");
                }
                sb.append("   relevance: ").append(String.format("%.2f", score)).append("\n\n");
            }
            return sb.toString().trim();
        } catch (java.net.SocketTimeoutException e) {
            log.warn("Tavily search timed out for: {}", query);
            return null;
        } catch (Exception e) {
            log.warn("Tavily search failed: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Bing 搜索（cn.bing.com，国内可访问）
     * 解析搜索结果 HTML，提取标题、摘要、URL
     */
    private String searchBing(String query) {
        try {
            String encodedQuery = URLEncoder.encode(query, StandardCharsets.UTF_8);
            String url = "https://cn.bing.com/search?q=" + encodedQuery + "&count=10";

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                    .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
                    .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    .timeout(Duration.ofSeconds(15))
                    .GET()
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            String html = response.body();
            log.debug("Bing response status: {}, body length: {}", response.statusCode(), html != null ? html.length() : 0);

            if (html == null || html.isBlank()) {
                log.warn("Bing search returned empty body for: {}", query);
                return null;
            }

            List<SearchResultItem> items = parseBingResults(html);
            if (items.isEmpty()) {
                log.warn("Bing search returned no parseable results for: {}", query);
                return null;
            }

            StringBuilder results = new StringBuilder();
            results.append("Web search results for '").append(query).append("':\n\n");
            for (int i = 0; i < items.size(); i++) {
                SearchResultItem item = items.get(i);
                results.append(i + 1).append(". ").append(item.title).append("\n");
                if (!item.snippet.isEmpty()) {
                    results.append("   ").append(item.snippet).append("\n");
                }
                if (!item.link.isEmpty()) {
                    results.append("   URL: ").append(item.link).append("\n");
                }
                results.append("\n");
            }
            return results.toString().trim();
        } catch (java.net.SocketTimeoutException e) {
            log.warn("Bing search timed out for: {} - {}", query, e.getMessage());
            return null;
        } catch (Exception e) {
            log.warn("Bing search failed: {}", e.getMessage());
            return null;
        }
    }

    /**
     * 解析 Bing 搜索结果 HTML
     */
    private List<SearchResultItem> parseBingResults(String html) {
        List<SearchResultItem> items = new ArrayList<>();

        Pattern algoBlockPattern = Pattern.compile(
            "<li[^>]*class=\"[^\"]*\\bb_algo\\b[^\"]*\"[^>]*>(.*?)</li>",
            Pattern.DOTALL | Pattern.CASE_INSENSITIVE
        );
        // 标题：<h2 class="..."><a href="URL" ...>标题</a></h2>
        Pattern titlePattern = Pattern.compile(
            "<h2[^>]*>\\s*<a[^>]*href=\"([^\"]+)\"[^>]*>(.*?)</a>",
            Pattern.DOTALL | Pattern.CASE_INSENSITIVE
        );
        // 摘要：<p class="b_lineclamp...">摘要</p>
        Pattern snippetPattern = Pattern.compile(
            "<p[^>]*class=\"[^\"]*b_lineclamp[^\"]*\"[^>]*>(.*?)</p>",
            Pattern.DOTALL | Pattern.CASE_INSENSITIVE
        );

        Matcher blockMatcher = algoBlockPattern.matcher(html);
        int count = 0;
        while (blockMatcher.find() && count < 6) {
            String block = blockMatcher.group(1);
            Matcher titleMatcher = titlePattern.matcher(block);
            if (titleMatcher.find()) {
                String link = titleMatcher.group(1).trim();
                String title = stripHtmlTags(titleMatcher.group(2)).trim();
                if (title.isEmpty()) continue;

                String snippet = "";
                Matcher snippetMatcher = snippetPattern.matcher(block);
                if (snippetMatcher.find()) {
                    snippet = stripHtmlTags(snippetMatcher.group(1)).trim();
                }

                count++;
                items.add(new SearchResultItem(title, link, snippet));
            }
        }
        return items;
    }

    /**
     * 移除 HTML 标签并解码常见实体
     */
    private String stripHtmlTags(String html) {
        return html.replaceAll("<[^>]+>", "").replaceAll("&amp;", "&")
                   .replaceAll("&lt;", "<").replaceAll("&gt;", ">")
                   .replaceAll("&quot;", "\"").replaceAll("&#39;", "'")
                   .replaceAll("&nbsp;", " ");
    }

    /**
     * 搜索结果项
     */
    private static class SearchResultItem {
        final String title;
        final String link;
        final String snippet;

        SearchResultItem(String title, String link, String snippet) {
            this.title = title;
            this.link = link;
            this.snippet = snippet;
        }
    }
}
