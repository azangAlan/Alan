package com.qcby.agent.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.qcby.agent.util.JwtUtil;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.HashMap;
import java.util.Map;

@Slf4j
@Component
public class ApiKeyAuthInterceptor implements HandlerInterceptor {

    @Value("${app.security.api-key:}")
    private String validApiKey;

    @Value("${app.security.api-key-header:X-API-Key}")
    private String apiKeyHeader;

    @Value("${app.security.public-mode:true}")
    private boolean publicMode;

    @Autowired
    private JwtUtil jwtUtil;

    private final ObjectMapper mapper = new ObjectMapper();

    private static final String ATTR_CURRENT_USER_ID = "currentUserId";

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        Integer jwtUserId = parseBearerToken(request);
        if (jwtUserId != null) {
            request.setAttribute(ATTR_CURRENT_USER_ID, jwtUserId);
        }

        if (publicMode) {
            return true;
        }

        if (jwtUserId != null) {
            log.debug("JWT 鉴权通过: userId={}, uri={}", jwtUserId, request.getRequestURI());
            return true;
        }

        String apiKey = request.getHeader(apiKeyHeader);
        if (apiKey != null && !apiKey.isBlank() && validApiKey.equals(apiKey)) {
            request.setAttribute(ATTR_CURRENT_USER_ID, 0);
            log.debug("API Key 鉴权通过: uri={}", request.getRequestURI());
            return true;
        }

        boolean hasJwtHeader = request.getHeader("Authorization") != null
                && !request.getHeader("Authorization").isBlank();
        if (hasJwtHeader) {
            log.warn("JWT 无效: uri={}", request.getRequestURI());
            writeError(response, 401, "UNAUTHORIZED", "Invalid or expired JWT token.");
            return false;
        }

        if (apiKey == null || apiKey.isBlank()) {
            log.warn("缺少鉴权信息 (JWT/API Key): uri={}", request.getRequestURI());
            writeError(response, 401, "UNAUTHORIZED",
                    "Missing authorization. Please set Authorization: Bearer <jwt> or " + apiKeyHeader + " header.");
            return false;
        }

        log.warn("API Key 无效: uri={}", request.getRequestURI());
        writeError(response, 401, "UNAUTHORIZED", "Invalid API Key.");
        return false;
    }

    private Integer parseBearerToken(HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || authHeader.isBlank()) {
            return null;
        }
        String trimmed = authHeader.trim();
        if (!trimmed.toLowerCase().startsWith("bearer ")) {
            return null;
        }
        String token = trimmed.substring(7).trim();
        if (token.isEmpty()) {
            return null;
        }
        return jwtUtil.parseUserId(token);
    }

    private void writeError(HttpServletResponse response, int status, String error, String message) throws Exception {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");

        Map<String, Object> body = new HashMap<>();
        body.put("error", error);
        body.put("message", message);
        body.put("status", status);

        response.getWriter().write(mapper.writeValueAsString(body));
    }
}
