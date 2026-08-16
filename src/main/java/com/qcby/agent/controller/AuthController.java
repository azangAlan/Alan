package com.qcby.agent.controller;

import com.qcby.agent.entity.UserEntity;
import com.qcby.agent.service.AuthService;
import com.qcby.agent.util.JwtUtil;
import io.jsonwebtoken.Claims;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    @Autowired
    private AuthService authService;

    @Autowired
    private JwtUtil jwtUtil;

    @PostMapping("/register")
    public Map<String, Object> register(@RequestBody Map<String, String> body) {
        String username = body.get("username");
        String password = body.get("password");
        UserEntity user = authService.register(username, password);
        Map<String, Object> result = new HashMap<>();
        result.put("userId", user.getId());
        result.put("username", user.getUsername());
        result.put("role", user.getRole());
        return result;
    }

    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody Map<String, String> body) {
        String username = body.get("username");
        String password = body.get("password");
        return authService.login(username, password);
    }

    @PostMapping("/guest")
    public Map<String, Object> guest(@RequestBody(required = false) Map<String, String> body) {
        String label = (body != null) ? body.get("label") : null;
        return authService.enterGuestMode(label);
    }

    @PostMapping("/guest/cleanup")
    public Map<String, Object> guestCleanup(@RequestBody Map<String, String> body) {
        String guestSessionId = body.get("guestSessionId");
        authService.cleanupGuest(guestSessionId);
        Map<String, Object> result = new HashMap<>();
        result.put("status", "cleaned");
        return result;
    }

    @PostMapping("/logout")
    public Map<String, Object> logout() {
        Map<String, Object> result = new HashMap<>();
        result.put("status", "ok");
        return result;
    }

    @GetMapping("/current-user")
    public Map<String, Object> currentUser(@RequestHeader(value = "Authorization", required = false) String authHeader) {
        Map<String, Object> result = new HashMap<>();
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            result.put("authenticated", false);
            return result;
        }
        String token = authHeader.substring(7);
        try {
            Claims claims = jwtUtil.validateToken(token);
            Integer userId = claims.get("uid", Integer.class);
            UserEntity user = authService.loadByUserId(userId);
            if (user != null) {
                result.put("authenticated", true);
                result.put("userId", user.getId());
                result.put("username", user.getUsername());
                result.put("role", user.getRole());
                result.put("guestSessionId", user.getGuestSessionId());
            } else {
                result.put("authenticated", false);
            }
        } catch (Exception e) {
            result.put("authenticated", false);
        }
        return result;
    }
}
