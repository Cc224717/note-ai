package com.noteai.admin.service;

import com.noteai.entity.Note;
import com.noteai.entity.User;
import com.noteai.mapper.NoteMapper;
import com.noteai.mapper.UserMapper;
import com.noteai.user.service.HotNoteRedisService;
import com.noteai.user.service.NoteService;
import com.noteai.utils.HashUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;

@Service
public class AdminService {
    private static final Logger log = LoggerFactory.getLogger(AdminService.class);

    private final UserMapper userMapper;
    private final NoteMapper noteMapper;
    private final NoteService noteService;
    private final HotNoteRedisService hotNoteRedisService;

    public AdminService(UserMapper userMapper,
                        NoteMapper noteMapper,
                        NoteService noteService,
                        HotNoteRedisService hotNoteRedisService) {
        this.userMapper = userMapper;
        this.noteMapper = noteMapper;
        this.noteService = noteService;
        this.hotNoteRedisService = hotNoteRedisService;
    }

    public List<Map<String, Object>> listUsers() {
        log.info("管理员查询用户列表");
        List<Map<String, Object>> rows = userMapper.findAllForAdmin();
        List<Map<String, Object>> list = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", row.get("id"));
            m.put("username", row.get("username"));
            m.put("nickname", row.get("nickname"));
            m.put("avatar", row.get("avatar"));
            m.put("role", row.get("role"));
            m.put("status", row.get("status"));
            m.put("createdAt", row.get("createdAt"));
            m.put("noteCount", row.get("noteCount"));
            list.add(m);
        }
        return list;
    }

    public void setUserStatus(String id, String status) {
        User user = userMapper.findById(id);
        if (user == null) throw new IllegalArgumentException("用户不存在");
        if ("admin".equals(user.getRole())) throw new IllegalArgumentException("不能禁用管理员账号");
        if (!"normal".equals(status) && !"disabled".equals(status)) {
            throw new IllegalArgumentException("状态非法");
        }
        userMapper.updateStatus(id, status);
        log.info("管理员更新用户状态 id={} status={}", id, status);
    }

    public void resetPassword(String id) {
        User user = userMapper.findById(id);
        if (user == null) throw new IllegalArgumentException("用户不存在");
        if ("admin".equals(user.getRole())) throw new IllegalArgumentException("不能重置管理员密码");
        userMapper.resetPassword(id, HashUtil.sha256("123456"));
        log.info("管理员重置密码 id={}", id);
    }

    public List<Map<String, Object>> reviewList() {
        log.info("管理员查询审核列表");
        List<Note> all = noteMapper.findAllForAdmin();
        List<Map<String, Object>> list = new ArrayList<>();
        for (Note n : all) {
            // 草稿不进入审核队列
            if ("draft".equals(n.getStatus())) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", n.getId());
            m.put("title", n.getTitle());
            m.put("author", n.getAuthorName());
            m.put("submitAt", n.getUpdatedAt());
            m.put("status", mapStatus(n.getStatus()));
            m.put("rawStatus", n.getStatus());
            list.add(m);
        }
        return list;
    }

    public void review(String id, boolean approve) {
        Note note = noteMapper.findById(id);
        if (note == null) throw new IllegalArgumentException("笔记不存在");
        if (!"pending".equals(note.getStatus())) {
            throw new IllegalArgumentException("仅待审核笔记可操作");
        }
        String status = approve ? "published" : "rejected";
        noteMapper.updateStatus(id, status, Instant.now().toString());
        log.info("管理员审核笔记 id={} approve={}", id, approve);
    }

    public Map<String, Object> dashboard() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("userCount", userMapper.countAll());
        data.put("studentCount", userMapper.countStudents());
        data.put("noteCount", noteMapper.countAll());
        data.put("pendingCount", noteMapper.countByStatus("pending"));
        data.put("publishedCount", noteMapper.countByStatus("published"));
        data.put("rejectedCount", noteMapper.countByStatus("rejected"));
        try {
            data.put("hotNotes", noteService.hotNotes(5));
        } catch (Exception e) {
            data.put("hotNotes", List.of());
            data.put("redisWarning", e.getMessage());
        }
        log.info("管理员看板统计 {}", data);
        return data;
    }

    private String mapStatus(String status) {
        if ("pending".equals(status)) return "待审核";
        if ("published".equals(status)) return "已通过";
        if ("rejected".equals(status)) return "已驳回";
        if ("draft".equals(status)) return "草稿";
        return status;
    }
}
