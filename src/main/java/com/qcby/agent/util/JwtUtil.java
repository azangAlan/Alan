package com.qcby.agent.util;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

@Slf4j
@Component
public class JwtUtil {

    @Value("${app.security.jwt-secret:industrial-agent-default-jwt-secret-key-2026}")
    private String jwtSecret;

    @Value("${app.security.jwt-expire-hours:24}")
    private Integer jwtExpireHours;

    private SecretKey getSigningKey() {
        byte[] keyBytes = jwtSecret.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < 32) {
            byte[] padded = new byte[32];
            System.arraycopy(keyBytes, 0, padded, 0, keyBytes.length);
            keyBytes = padded;
        }
        return Keys.hmacShaKeyFor(keyBytes);
    }

    public String generateToken(Integer userId) {
        return generateToken(userId, null, null);
    }

    public String generateToken(Integer userId, String username, String role) {
        long expirationMs = jwtExpireHours * 3600L * 1000L;
        var builder = Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("uid", userId)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + expirationMs));
        if (username != null) builder.claim("uname", username);
        if (role != null) builder.claim("role", role);
        return builder.signWith(getSigningKey()).compact();
    }

    public Claims validateToken(String token) {
        return Jwts.parser()
                .verifyWith(getSigningKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public boolean isValidToken(String token) {
        try {
            validateToken(token);
            return true;
        } catch (Exception e) {
            log.debug("JWT 无效: {}", e.getMessage());
            return false;
        }
    }

    public Integer parseUserId(String token) {
        try {
            Claims claims = validateToken(token);
            Object uid = claims.get("uid");
            if (uid != null) {
                return ((Number) uid).intValue();
            }
            String subject = claims.getSubject();
            if (subject != null && !subject.isBlank()) {
                return Integer.parseInt(subject);
            }
            return null;
        } catch (Exception e) {
            log.warn("JWT 解析失败: {}", e.getMessage());
            return null;
        }
    }
}
