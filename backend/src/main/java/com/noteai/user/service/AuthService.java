package com.noteai.user.service;

import com.noteai.entity.User;
import com.noteai.mapper.UserMapper;
import com.noteai.utils.HashUtil;
import com.noteai.utils.TokenUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class AuthService {
    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserMapper userMapper;

    public AuthService(UserMapper userMapper) {
        this.userMapper = userMapper;
    }

    public Map<String, Object> login(String username, String password) {
        if (username.isEmpty() || password.isEmpty()) {
            throw new IllegalArgumentException("账号或密码不能为空");
        }
        User user = userMapper.findByUsername(username);
        if (user == null || !HashUtil.sha256(password).equals(user.getPasswordHash())) {
            throw new IllegalArgumentException("账号或密码错误");
        }
        if ("disabled".equalsIgnoreCase(user.getStatus())) {
            throw new IllegalArgumentException("账号已被禁用");
        }
        log.info("用户登录成功 username={} role={}", user.getUsername(), user.getRole());
        return authPayload(user);
    }

    public Map<String, Object> register(String username, String password, String nickname) {
        if (username.length() < 3) throw new IllegalArgumentException("账号至少 3 位");
        if (password.length() < 6) throw new IllegalArgumentException("密码至少 6 位");
        if (userMapper.findByUsername(username) != null) throw new IllegalArgumentException("账号已存在");

        User user = new User();
        user.setId("u-" + UUID.randomUUID().toString().substring(0, 8));
        user.setUsername(username);
        user.setPasswordHash(HashUtil.sha256(password));
        user.setNickname(nickname == null || nickname.isBlank() ? username : nickname);
        user.setAvatar("https://api.dicebear.com/7.x/avataaars/svg?seed=" + username);
        user.setRole(username.toLowerCase().contains("admin") ? "admin" : "student");
        user.setStatus("normal");
        user.setCreatedAt(Instant.now().toString());
        userMapper.insert(user);
        log.info("用户注册成功 username={} role={}", user.getUsername(), user.getRole());
        return authPayload(user);
    }

    public Map<String, Object> updateProfile(User current, String nickname, String avatar) {
        if (nickname == null || nickname.isBlank()) throw new IllegalArgumentException("昵称不能为空");
        if (nickname.length() > 32) throw new IllegalArgumentException("昵称最多 32 个字符");
        if (avatar == null || avatar.isBlank()) throw new IllegalArgumentException("请选择头像");
        if (avatar.length() > 500) throw new IllegalArgumentException("头像地址过长");

        userMapper.updateProfile(current.getId(), nickname.trim(), avatar.trim());
        User user = userMapper.findById(current.getId());
        log.info("更新资料 user={}", user.getUsername());
        return userInfo(user);
    }

    private Map<String, Object> authPayload(User user) {
        Map<String, Object> data = new HashMap<>();
        data.put("token", TokenUtil.create(user.getId()));
        data.put("userInfo", userInfo(user));
        return data;
    }

    private Map<String, Object> userInfo(User user) {
        Map<String, Object> userInfo = new HashMap<>();
        userInfo.put("id", user.getId());
        userInfo.put("username", user.getUsername());
        userInfo.put("nickname", user.getNickname());
        userInfo.put("avatar", user.getAvatar());
        userInfo.put("role", user.getRole());
        return userInfo;
    }
}
