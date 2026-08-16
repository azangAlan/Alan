package com.qcby.agent.tool;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * 工具结果缓存
 *
 * 职责：缓存只读工具的执行结果，相同输入在 TTL 内不重复调用外部 API。
 *
 * 适用工具：
 *   - web_search：相同搜索词 5 分钟内的结果可复用
 *   - fetch_url：相同 URL 10 分钟内的内容可复用
 *   - check_url：相同 URL 2 分钟内的状态可复用
 *   - get_current_time：不缓存（每次必须实时）
 *
 * 不缓存的工具：
 *   - sleep（有副作用）
 *   - 任何带写操作的工具
 *
 * 缓存键：tool_cache:{toolName}:{argsHash}
 *   argsHash 用 toolName + args 的 MD5，避免长 URL 占用 Redis key
 */
@Slf4j
@Component
public class ToolResultCache {

    @Autowired
    private StringRedisTemplate redisTemplate;

    private final ObjectMapper mapper = new ObjectMapper();

    private static final String CACHE_PREFIX = "tool_cache:";
    private static final Duration DEFAULT_TTL = Duration.ofMinutes(5);

    /**
     * 获取缓存的工具结果
     *
     * @param toolName 工具名
     * @param args     工具参数
     * @return 缓存的结果，无缓存返回 null
     */
    public String get(String toolName, java.util.Map<String, Object> args) {
        if (!isCacheable(toolName)) return null;
        try {
            String key = buildKey(toolName, args);
            String cached = redisTemplate.opsForValue().get(key);
            if (cached != null) {
                log.info("Tool cache HIT: {} key={}", toolName, key);
                return cached;
            }
            log.debug("Tool cache MISS: {} key={}", toolName, key);
            return null;
        } catch (Exception e) {
            log.warn("Tool cache get failed: {}", e.getMessage());
            return null;
        }
    }

    /**
     * 缓存工具结果
     *
     * @param toolName 工具名
     * @param args     工具参数
     * @param result   工具结果
     */
    public void put(String toolName, java.util.Map<String, Object> args, String result) {
        if (!isCacheable(toolName)) return;
        try {
            String key = buildKey(toolName, args);
            Duration ttl = getTtl(toolName);
            redisTemplate.opsForValue().set(key, result, ttl);
            log.debug("Tool cache PUT: {} key={} ttl={}s", toolName, key, ttl.getSeconds());
        } catch (Exception e) {
            log.warn("Tool cache put failed: {}", e.getMessage());
        }
    }

    /**
     * 判断工具是否可缓存（只读、无副作用、调用外部 API 的工具）
     */
    private boolean isCacheable(String toolName) {
        return "web_search".equals(toolName)
                || "fetch_url".equals(toolName)
                || "check_url".equals(toolName);
        // get_current_time / sleep / calculator 不缓存
    }

    /**
     * 不同工具的缓存 TTL
     */
    private Duration getTtl(String toolName) {
        return switch (toolName) {
            case "web_search" -> Duration.ofMinutes(5);    // 搜索结果 5 分钟
            case "fetch_url" -> Duration.ofMinutes(10);    // 网页内容 10 分钟
            case "check_url" -> Duration.ofMinutes(2);     // URL 状态 2 分钟
            default -> DEFAULT_TTL;
        };
    }

    /**
     * 构建缓存 key
     *   格式：tool_cache:{toolName}:{md5(args)}
     *   用 MD5 压缩，避免长 URL 导致 Redis key 过长
     */
    private String buildKey(String toolName, java.util.Map<String, Object> args) {
        try {
            String argsJson = mapper.writeValueAsString(args != null ? args : java.util.Map.of());
            String argsHash = md5(toolName + ":" + argsJson);
            return CACHE_PREFIX + toolName + ":" + argsHash;
        } catch (Exception e) {
            // 降级：直接用 toString
            return CACHE_PREFIX + toolName + ":" + (args != null ? args.hashCode() : 0);
        }
    }

    private String md5(String input) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(input.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            return String.valueOf(input.hashCode());
        }
    }
}
