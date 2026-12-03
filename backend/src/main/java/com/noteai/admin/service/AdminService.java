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
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

@Service
public class AdminService {
    private static final Logger log = LoggerFactory.getLogger(AdminService.class);
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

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

    public Map<String, Object> listUsers(int page, int pageSize, String keyword, String role, String status) {
        log.info("管理员查询用户列表 page={} size={} keyword={} role={} status={}",
                page, pageSize, keyword, role, status);
        page = Math.max(1, page);
        pageSize = Math.min(100, Math.max(1, pageSize));
        String kw = keyword == null ? "" : keyword.trim().toLowerCase();
        String roleFilter = role == null ? "" : role.trim();
        String statusFilter = status == null ? "" : status.trim();

        List<Map<String, Object>> list = new ArrayList<>();
        for (Map<String, Object> row : userMapper.findAllForAdmin()) {
            String id = str(row.get("id"));
            String username = str(row.get("username"));
            String nickname = str(row.get("nickname"));
            String rowRole = str(row.get("role"));
            String rowStatus = str(row.get("status"));
            if (!roleFilter.isEmpty() && !roleFilter.equals(rowRole)) continue;
            if (!statusFilter.isEmpty() && !statusFilter.equals(rowStatus)) continue;
            if (!kw.isEmpty()) {
                String hay = (id + " " + username + " " + nickname).toLowerCase();
                if (!hay.contains(kw)) continue;
            }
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
        return pageResult(list, page, pageSize);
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

    public Map<String, Object> reviewList(int page, int pageSize, String status, String keyword) {
        log.info("管理员查询审核列表 page={} size={} status={} keyword={}", page, pageSize, status, keyword);
        page = Math.max(1, page);
        pageSize = Math.min(100, Math.max(1, pageSize));
        String statusFilter = status == null ? "" : status.trim();
        String kw = keyword == null ? "" : keyword.trim().toLowerCase();

        List<Map<String, Object>> list = new ArrayList<>();
        for (Note n : noteMapper.findAllForAdmin()) {
            // 草稿不进入审核队列
            if ("draft".equals(n.getStatus())) continue;
            if (!statusFilter.isEmpty() && !statusFilter.equals(n.getStatus())) continue;
            if (!kw.isEmpty()) {
                String hay = ((n.getTitle() == null ? "" : n.getTitle()) + " "
                        + (n.getAuthorName() == null ? "" : n.getAuthorName())).toLowerCase();
                if (!hay.contains(kw)) continue;
            }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", n.getId());
            m.put("title", n.getTitle());
            m.put("summary", n.getSummary());
            m.put("author", n.getAuthorName());
            m.put("subject", n.getSubjectName());
            m.put("topic", n.getTopicName());
            m.put("submitAt", n.getUpdatedAt());
            m.put("status", mapStatus(n.getStatus()));
            m.put("rawStatus", n.getStatus());
            m.put("rejectReason", n.getRejectReason() == null ? "" : n.getRejectReason());
            list.add(m);
        }
        return pageResult(list, page, pageSize);
    }

    private Map<String, Object> pageResult(List<Map<String, Object>> all, int page, int pageSize) {
        int total = all.size();
        int from = Math.min((page - 1) * pageSize, total);
        int to = Math.min(from + pageSize, total);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("list", all.subList(from, to));
        data.put("total", total);
        data.put("page", page);
        data.put("pageSize", pageSize);
        return data;
    }

    private String str(Object o) {
        return o == null ? "" : String.valueOf(o);
    }

    public Map<String, Object> reviewDetail(String id) {
        Note note = noteMapper.findById(id);
        if (note == null) throw new IllegalArgumentException("笔记不存在");
        if ("draft".equals(note.getStatus())) {
            throw new IllegalArgumentException("草稿不在审核范围");
        }
        Map<String, Object> vo = noteService.toVo(note, true);
        vo.put("statusLabel", mapStatus(note.getStatus()));
        vo.put("rejectReason", note.getRejectReason() == null ? "" : note.getRejectReason());
        return vo;
    }

    public void review(String id, boolean approve, String reason) {
        Note note = noteMapper.findById(id);
        if (note == null) throw new IllegalArgumentException("笔记不存在");
        if (!"pending".equals(note.getStatus())) {
            throw new IllegalArgumentException("仅待审核笔记可操作");
        }
        String now = Instant.now().toString();
        if (approve) {
            noteMapper.updateStatus(id, "published", null, now);
            log.info("管理员审核通过 id={}", id);
            return;
        }
        String rejectReason = reason == null ? "" : reason.trim();
        if (rejectReason.isEmpty()) {
            throw new IllegalArgumentException("驳回时必须填写理由");
        }
        if (rejectReason.length() > 500) {
            throw new IllegalArgumentException("驳回理由过长");
        }
        noteMapper.updateStatus(id, "rejected", rejectReason, now);
        try {
            hotNoteRedisService.removeFromHot(id);
        } catch (Exception e) {
            log.warn("移除热门失败 id={}: {}", id, e.getMessage());
        }
        log.info("管理员审核驳回 id={} reason={}", id, rejectReason);
    }

    /** 已发布笔记下架 */
    public void takeDown(String id, String reason) {
        Note note = noteMapper.findById(id);
        if (note == null) throw new IllegalArgumentException("笔记不存在");
        if (!"published".equals(note.getStatus())) {
            throw new IllegalArgumentException("仅已发布笔记可下架");
        }
        String offlineReason = reason == null ? "" : reason.trim();
        if (offlineReason.isEmpty()) {
            offlineReason = "内容违规或不适宜公开";
        }
        if (offlineReason.length() > 500) {
            throw new IllegalArgumentException("下架理由过长");
        }
        noteMapper.updateStatus(id, "offline", offlineReason, Instant.now().toString());
        try {
            hotNoteRedisService.removeFromHot(id);
        } catch (Exception e) {
            log.warn("移除热门失败 id={}: {}", id, e.getMessage());
        }
        log.info("管理员下架笔记 id={} reason={}", id, offlineReason);
    }

    public Map<String, Object> dashboard() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("userCount", userMapper.countAll());
        data.put("studentCount", userMapper.countStudents());
        data.put("noteCount", noteMapper.countAll());
        data.put("pendingCount", noteMapper.countByStatus("pending"));
        data.put("publishedCount", noteMapper.countByStatus("published"));
        data.put("rejectedCount", noteMapper.countByStatus("rejected"));
        data.put("offlineCount", noteMapper.countByStatus("offline"));

        LocalDate today = LocalDate.now(ZONE);
        String since = today.minusDays(6).toString();
        Map<String, Integer> userDayMap = toDayCountMap(userMapper.countCreatedByDaySince(since));
        Map<String, Integer> noteDayMap = toDayCountMap(noteMapper.countCreatedByDaySince(since));

        List<String> trendDays = new ArrayList<>();
        List<Integer> newUsers = new ArrayList<>();
        List<Integer> newNotes = new ArrayList<>();
        for (int i = 6; i >= 0; i--) {
            LocalDate d = today.minusDays(i);
            String key = d.toString();
            trendDays.add(String.format("%02d-%02d", d.getMonthValue(), d.getDayOfMonth()));
            newUsers.add(userDayMap.getOrDefault(key, 0));
            newNotes.add(noteDayMap.getOrDefault(key, 0));
        }
        Map<String, Object> trend = new LinkedHashMap<>();
        trend.put("days", trendDays);
        trend.put("newUsers", newUsers);
        trend.put("newNotes", newNotes);
        data.put("trend", trend);

        List<Map<String, Object>> categoryStats = new ArrayList<>();
        for (Map<String, Object> row : noteMapper.countBySubject()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("name", String.valueOf(row.get("name")));
            item.put("value", toInt(row.get("cnt")));
            categoryStats.add(item);
        }
        data.put("categoryStats", categoryStats);

        try {
            data.put("hotNotes", noteService.hotNotes(5));
        } catch (Exception e) {
            data.put("hotNotes", List.of());
            data.put("redisWarning", e.getMessage());
        }
        log.info("管理员看板统计 userCount={} noteCount={}", data.get("userCount"), data.get("noteCount"));
        return data;
    }

    private Map<String, Integer> toDayCountMap(List<Map<String, Object>> rows) {
        Map<String, Integer> map = new HashMap<>();
        if (rows == null) return map;
        for (Map<String, Object> row : rows) {
            Object day = row.get("day");
            if (day == null) continue;
            map.put(String.valueOf(day), toInt(row.get("cnt")));
        }
        return map;
    }

    private int toInt(Object o) {
        if (o == null) return 0;
        if (o instanceof Number n) return n.intValue();
        try {
            return Integer.parseInt(String.valueOf(o));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private String mapStatus(String status) {
        if ("pending".equals(status)) return "待审核";
        if ("published".equals(status)) return "已通过";
        if ("rejected".equals(status)) return "已驳回";
        if ("offline".equals(status)) return "已下架";
        if ("draft".equals(status)) return "草稿";
        return status;
    }
}
