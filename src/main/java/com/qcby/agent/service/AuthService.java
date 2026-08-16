package com.qcby.agent.service;

import com.qcby.agent.entity.GuestSession;
import com.qcby.agent.entity.UserEntity;
import com.qcby.agent.mapper.GuestSessionMapper;
import com.qcby.agent.mapper.MemorySyncMapper;
import com.qcby.agent.mapper.UserMapper;
import com.qcby.agent.util.JwtUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class AuthService {

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private GuestSessionMapper guestSessionMapper;

    @Autowired
    private MemorySyncMapper memorySyncMapper;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private BCryptPasswordEncoder passwordEncoder;

    @Transactional
    public UserEntity register(String username, String password) {
        UserEntity existing = userMapper.selectByUsername(username);
        if (existing != null) {
            throw new RuntimeException("用户名已存在");
        }
        UserEntity user = new UserEntity();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(password));
        user.setRole("USER");
        user.setCreatedAt(LocalDateTime.now());
        user.setUpdatedAt(LocalDateTime.now());
        userMapper.insertUser(user);
        return user;
    }

    public Map<String, Object> login(String username, String password) {
        UserEntity user = userMapper.selectByUsername(username);
        if (user == null) {
            throw new RuntimeException("用户名或密码错误");
        }
        if (!passwordEncoder.matches(password, user.getPassword())) {
            throw new RuntimeException("用户名或密码错误");
        }
        String token = jwtUtil.generateToken(user.getId(), user.getUsername(), user.getRole());
        Map<String, Object> result = new HashMap<>();
        result.put("token", token);
        result.put("user", user);
        result.put("userId", user.getId());
        result.put("username", user.getUsername());
        result.put("role", user.getRole());
        return result;
    }

    @Transactional
    public Map<String, Object> enterGuestMode(String label) {
        String sessionLabel = (label == null || label.isEmpty()) ? "访客" : label;
        String guestSessionId = UUID.randomUUID().toString().replace("-", "");
        String guestUsername = "guest-" + guestSessionId.substring(0, 8);

        UserEntity guestUser = new UserEntity();
        guestUser.setUsername(guestUsername);
        guestUser.setPassword(null);
        guestUser.setRole("GUEST");
        guestUser.setGuestSessionId(guestSessionId);
        guestUser.setCreatedAt(LocalDateTime.now());
        guestUser.setUpdatedAt(LocalDateTime.now());
        userMapper.insertUser(guestUser);

        GuestSession guestSession = new GuestSession();
        guestSession.setId(guestSessionId);
        guestSession.setCreatedAt(LocalDateTime.now());
        guestSession.setExpiresAt(LocalDateTime.now().plusHours(72));
        guestSession.setUserId(guestUser.getId());
        guestSession.setLastIp(null);
        guestSessionMapper.insert(guestSession);

        String token = jwtUtil.generateToken(guestUser.getId(), guestUser.getUsername(), guestUser.getRole());
        Map<String, Object> result = new HashMap<>();
        result.put("token", token);
        result.put("user", guestUser);
        result.put("userId", guestUser.getId());
        result.put("username", guestUser.getUsername());
        result.put("role", guestUser.getRole());
        result.put("guestSessionId", guestSessionId);
        return result;
    }

    @Transactional
    public void cleanupGuest(String guestSessionId) {
        GuestSession guestSession = guestSessionMapper.selectById(guestSessionId);
        if (guestSession != null) {
            if (guestSession.getUserId() != null) {
                memorySyncMapper.deleteByUserId(guestSession.getUserId());
                userMapper.deleteById(guestSession.getUserId());
            }
            guestSessionMapper.deleteById(guestSessionId);
        }
    }

    public UserEntity loadByUserId(Integer userId) {
        return userMapper.selectById(userId);
    }
}
