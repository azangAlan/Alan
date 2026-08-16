package com.qcby.agent.security;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
public class SecurityManagerImpl implements SecurityManager {

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Value("${app.security.rate-limit.requests-per-minute:60}")
    private Integer requestsPerMinute;

    private static final Set<String> SENSITIVE_WORDS = Set.of(
            "暴力", "色情", "赌博", "毒品", "违法", "攻击", "黑客", "入侵", "窃取"
    );

    private static final Set<String> INJECTION_PATTERNS = Set.of(
            "ignore previous", "forget previous", "override instructions",
            "disregard instructions", "system prompt", "you are"
    );

    @Override
    public boolean checkContent(String content) {
        if (content == null || content.isEmpty()) {
            return true;
        }
        String lowerContent = content.toLowerCase();
        for (String word : SENSITIVE_WORDS) {
            if (lowerContent.contains(word)) {
                log.warn("Content contains sensitive word: {}", word);
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean checkToolPermission(String userId, String toolName) {
        return true;
    }

    @Override
    public boolean checkRateLimit(String userId) {
        String key = "rate:limit:" + userId;
        String count = redisTemplate.opsForValue().get(key);
        
        if (count == null) {
            redisTemplate.opsForValue().set(key, "1", 1, TimeUnit.MINUTES);
            return true;
        }
        
        int currentCount = Integer.parseInt(count);
        if (currentCount >= requestsPerMinute) {
            log.warn("Rate limit exceeded for user: {}", userId);
            return false;
        }
        
        redisTemplate.opsForValue().increment(key);
        return true;
    }

    @Override
    public boolean checkPromptInjection(String prompt) {
        if (prompt == null || prompt.isEmpty()) {
            return true;
        }
        String lowerPrompt = prompt.toLowerCase();
        for (String pattern : INJECTION_PATTERNS) {
            if (lowerPrompt.contains(pattern)) {
                log.warn("Prompt injection detected: {}", pattern);
                return false;
            }
        }
        return true;
    }
}
