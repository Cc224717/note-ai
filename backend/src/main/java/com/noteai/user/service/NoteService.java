package com.noteai.user.service;

import com.noteai.entity.Category;
import com.noteai.entity.Note;
import com.noteai.entity.User;
import com.noteai.mapper.CategoryMapper;
import com.noteai.mapper.NoteMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;

@Service
public class NoteService {
    private static final Logger log = LoggerFactory.getLogger(NoteService.class);

    private final NoteMapper noteMapper;
    private final CategoryMapper categoryMapper;
    private final HotNoteRedisService hotNoteRedisService;
    private final NoteAiStructureService noteAiStructureService;

    public NoteService(NoteMapper noteMapper,
                       CategoryMapper categoryMapper,
                       HotNoteRedisService hotNoteRedisService,
                       NoteAiStructureService noteAiStructureService) {
        this.noteMapper = noteMapper;
        this.categoryMapper = categoryMapper;
        this.hotNoteRedisService = hotNoteRedisService;
        this.noteAiStructureService = noteAiStructureService;
    }

    public Map<String, Object> list(int page, int pageSize, String keyword, String subject,
                                    String topic, boolean onlyMine, User user) {
        page = Math.max(1, page);
        pageSize = Math.min(50, Math.max(1, pageSize));

        Map<String, Object> params = new HashMap<>();
        params.put("keyword", keyword == null ? "" : keyword.trim().toLowerCase());
        params.put("subject", subject == null ? "" : subject.trim());
        params.put("topic", topic == null ? "" : topic.trim());
        params.put("mine", onlyMine);
        params.put("authorId", user == null ? null : user.getId());
        params.put("limit", pageSize);
        params.put("offset", (page - 1) * pageSize);

        List<Note> rows = noteMapper.search(params);
        int total = noteMapper.countSearch(params);
        log.info("查询笔记列表 page={} size={} total={} mine={}", page, pageSize, total, onlyMine);

        List<Map<String, Object>> list = new ArrayList<>();
        for (Note n : rows) {
            list.add(toVo(n, false, user));
        }
        Map<String, Object> data = new HashMap<>();
        data.put("list", list);
        data.put("total", total);
        data.put("page", page);
        data.put("pageSize", pageSize);
        return data;
    }

    /** 仅「已发布且公开」的笔记对所有人可见；其余仅作者本人或管理员可见 */
    public static boolean canView(Note note, User user) {
        if ("published".equals(note.getStatus()) && note.getIsPublic() != null && note.getIsPublic() == 1) {
            return true;
        }
        return user != null && (user.getId().equals(note.getAuthorId()) || "admin".equals(user.getRole()));
    }

    public Map<String, Object> detail(String id, User user) {
        Note note = noteMapper.findById(id);
        if (note == null || !canView(note, user)) return null;
        try {
            hotNoteRedisService.recordView(id);
        } catch (Exception e) {
            log.warn("Redis 浏览计数失败: {}", e.getMessage());
        }
        return toVo(note, true, user);
    }

    /** 点赞 / 取消点赞（需登录） */
    public Map<String, Object> toggleLike(String id, User user) {
        Note note = noteMapper.findById(id);
        if (note == null || !canView(note, user)) {
            throw new IllegalArgumentException("笔记不存在");
        }
        boolean liked;
        if (noteMapper.hasLiked(id, user.getId()) > 0) {
            noteMapper.deleteLike(id, user.getId());
            noteMapper.adjustLikes(id, -1);
            liked = false;
        } else {
            noteMapper.insertLike(id, user.getId(), Instant.now().toString());
            noteMapper.adjustLikes(id, 1);
            liked = true;
        }
        int likes = noteMapper.getLikes(id) == null ? 0 : noteMapper.getLikes(id);
        int favorites = noteMapper.getFavorites(id) == null ? 0 : noteMapper.getFavorites(id);
        long views = ensureViewsAboveEngagement(id, likes, favorites);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("liked", liked);
        data.put("likes", likes);
        data.put("views", views);
        log.info("切换点赞 noteId={} user={} liked={}", id, user.getUsername(), liked);
        return data;
    }

    /** 收藏 / 取消收藏（需登录） */
    public Map<String, Object> toggleFavorite(String id, User user) {
        Note note = noteMapper.findById(id);
        if (note == null || !canView(note, user)) {
            throw new IllegalArgumentException("笔记不存在");
        }
        boolean favorited;
        if (noteMapper.hasFavorited(id, user.getId()) > 0) {
            noteMapper.deleteFavorite(id, user.getId());
            noteMapper.adjustFavorites(id, -1);
            favorited = false;
        } else {
            noteMapper.insertFavorite(id, user.getId(), Instant.now().toString());
            noteMapper.adjustFavorites(id, 1);
            favorited = true;
        }
        int likes = noteMapper.getLikes(id) == null ? 0 : noteMapper.getLikes(id);
        int favorites = noteMapper.getFavorites(id) == null ? 0 : noteMapper.getFavorites(id);
        long views = ensureViewsAboveEngagement(id, likes, favorites);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("favorited", favorited);
        data.put("favorites", favorites);
        data.put("views", views);
        log.info("切换收藏 noteId={} user={} favorited={}", id, user.getUsername(), favorited);
        return data;
    }

    public Map<String, Object> save(Map<String, Object> body, User user) {
        String title = str(body.get("title")).trim();
        String subjectName = str(body.get("subject")).trim();
        String topicName = str(body.get("topic")).trim();
        String content = str(body.get("content"));
        boolean isPublic = body.get("isPublic") == null || Boolean.TRUE.equals(body.get("isPublic"));
        // 学生发布进入 pending，需管理员审核；draft 保持草稿
        String reqStatus = str(body.get("status"));
        String status = "draft".equals(reqStatus) ? "draft" : "pending";
        String id = str(body.get("id"));
        String coverInput = str(body.get("cover")).trim();

        @SuppressWarnings("unchecked")
        List<String> tags = body.get("tags") instanceof List ? (List<String>) body.get("tags") : List.of();

        if (title.isEmpty()) throw new IllegalArgumentException("标题不能为空");
        if (subjectName.isEmpty()) throw new IllegalArgumentException("请选择学科");
        if (topicName.isEmpty()) throw new IllegalArgumentException("请选择细分主题");

        Category subject = categoryMapper.findSubjectByName(subjectName);
        if (subject == null) throw new IllegalArgumentException("学科不存在");
        Category topic = categoryMapper.findTopicByName(topicName, subject.getId());
        if (topic == null) throw new IllegalArgumentException("细分主题不存在");

        String summary = content.replaceAll("[#>*`_\\-\\[\\]()]", " ").replaceAll("\\s+", " ").trim();
        if (summary.length() > 80) summary = summary.substring(0, 80);
        if (summary.isEmpty()) summary = title;
        String cover = coverInput.isEmpty()
                ? "https://placehold.co/600x360/409EFF/ffffff?text=" +
                java.net.URLEncoder.encode(title.substring(0, Math.min(8, title.length())), java.nio.charset.StandardCharsets.UTF_8)
                : coverInput;
        String now = Instant.now().toString();

        if (!id.isEmpty()) {
            Note existed = noteMapper.findById(id);
            if (existed == null) throw new IllegalArgumentException("笔记不存在");
            if (!existed.getAuthorId().equals(user.getId()) && !"admin".equals(user.getRole())) {
                throw new SecurityException("无权编辑该笔记");
            }
            existed.setTitle(title);
            existed.setSummary(summary);
            existed.setCover(cover);
            existed.setContent(content);
            existed.setSubjectId(subject.getId());
            existed.setTopicId(topic.getId());
            existed.setIsPublic(isPublic ? 1 : 0);
            existed.setStatus(status);
            // 重新提交审核时清空驳回 / 下架理由
            existed.setRejectReason(null);
            existed.setUpdatedAt(now);
            noteMapper.update(existed);
            syncTags(id, tags);
            log.info("更新笔记 id={} user={} status={}", id, user.getUsername(), status);
            return Map.of("id", id, "status", status);
        }

        Note note = new Note();
        note.setId("note-" + UUID.randomUUID().toString().substring(0, 8));
        note.setTitle(title);
        note.setSummary(summary);
        note.setCover(cover);
        note.setContent(content);
        note.setAuthorId(user.getId());
        note.setSubjectId(subject.getId());
        note.setTopicId(topic.getId());
        note.setIsPublic(isPublic ? 1 : 0);
        note.setStatus(status);
        note.setLikes(0);
        note.setFavorites(0);
        note.setCreatedAt(now);
        note.setUpdatedAt(now);
        noteMapper.insert(note);
        syncTags(note.getId(), tags);
        log.info("新建笔记 id={} user={} status={}", note.getId(), user.getUsername(), status);
        return Map.of("id", note.getId(), "status", status);
    }

    public Map<String, Object> aiStructure(String id, User user) {
        Note note = noteMapper.findById(id);
        if (note == null || !canView(note, user)) return null;
        log.info("AI 结构化笔记 id={}", id);
        Map<String, Object> structured = noteAiStructureService.structureNote(
                note.getTitle(), note.getSubjectName(), note.getTopicName(), note.getContent());
        Map<String, Object> data = new LinkedHashMap<>(structured);
        data.put("noteId", id);
        data.put("title", note.getTitle());
        // 兼容旧接口字段
        data.put("summary", structured.get("summary"));
        return data;
    }

    public Map<String, Object> aiStructureDraft(String title, String subject, String topic, String content) {
        log.info("AI 结构化草稿 title={}", title);
        Map<String, Object> structured = noteAiStructureService.structureNote(title, subject, topic, content);
        Map<String, Object> data = new LinkedHashMap<>(structured);
        data.put("title", title);
        data.put("summary", structured.get("summary"));
        return data;
    }

    public List<Map<String, Object>> hotNotes(int limit) {
        // 多取一些，过滤掉已下架 / 非公开后仍尽量凑满
        List<HotNoteRedisService.HotItem> hot = hotNoteRedisService.topHot(Math.max(limit * 3, limit));
        List<Map<String, Object>> list = new ArrayList<>();
        for (HotNoteRedisService.HotItem item : hot) {
            if (list.size() >= limit) break;
            Note n = noteMapper.findById(item.noteId());
            if (n == null) continue;
            if (!"published".equals(n.getStatus())) continue;
            if (n.getIsPublic() == null || n.getIsPublic() != 1) continue;
            Map<String, Object> vo = toVo(n, false, null);
            vo.put("hotScore", item.score());
            list.add(vo);
        }
        return list;
    }

    private void syncTags(String noteId, List<String> tags) {
        noteMapper.clearTags(noteId);
        for (String raw : tags) {
            if (raw == null) continue;
            String name = raw.trim();
            if (name.isEmpty()) continue;
            String tagId = noteMapper.findTagId(name);
            if (tagId == null) {
                tagId = "tag-" + UUID.randomUUID().toString().substring(0, 8);
                noteMapper.insertTag(tagId, name);
            }
            noteMapper.linkTag(noteId, tagId);
        }
    }

    public Map<String, Object> toVo(Note n, boolean withContent) {
        return toVo(n, withContent, null);
    }

    public Map<String, Object> toVo(Note n, boolean withContent, User user) {
        Map<String, Object> author = new LinkedHashMap<>();
        author.put("name", n.getAuthorName());
        author.put("avatar", n.getAuthorAvatar());

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", n.getId());
        m.put("title", n.getTitle());
        m.put("summary", n.getSummary());
        m.put("cover", n.getCover());
        m.put("tags", noteMapper.findTags(n.getId()));
        m.put("author", author);
        int likes = n.getLikes() == null ? 0 : n.getLikes();
        int favorites = n.getFavorites() == null ? 0 : n.getFavorites();
        m.put("likes", likes);
        m.put("favorites", favorites);
        // 规则：观看次数必须大于点赞、收藏中的较大值
        m.put("views", ensureViewsAboveEngagement(n.getId(), likes, favorites));
        m.put("liked", user != null && noteMapper.hasLiked(n.getId(), user.getId()) > 0);
        m.put("favorited", user != null && noteMapper.hasFavorited(n.getId(), user.getId()) > 0);
        m.put("subject", n.getSubjectName());
        m.put("topic", n.getTopicName());
        m.put("isPublic", n.getIsPublic() != null && n.getIsPublic() == 1);
        m.put("status", n.getStatus());
        m.put("rejectReason", n.getRejectReason() == null ? "" : n.getRejectReason());
        if (withContent) m.put("content", n.getContent());
        m.put("createdAt", n.getCreatedAt());
        return m;
    }

    private long safeViews(String noteId) {
        try {
            return hotNoteRedisService.getViews(noteId);
        } catch (Exception e) {
            return 0;
        }
    }

    /** 观看数 = max(真实浏览, max(点赞,收藏)+1) */
    private long ensureViewsAboveEngagement(String noteId, int likes, int favorites) {
        long minViews = Math.max(likes, favorites) + 1L;
        try {
            return hotNoteRedisService.ensureMinViews(noteId, minViews);
        } catch (Exception e) {
            long views = safeViews(noteId);
            return Math.max(views, minViews);
        }
    }

    private String str(Object o) {
        return o == null ? "" : String.valueOf(o);
    }
}
