package com.noteai.user.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Redis 业务：笔记浏览热度排行（big_event 未覆盖的独立功能）
 */
@Service
public class HotNoteRedisService {
    private static final Logger log = LoggerFactory.getLogger(HotNoteRedisService.class);

    private final StringRedisTemplate redis;

    @Value("${noteai.redis.hot-notes-key:noteai:hot:notes}")
    private String hotKey;

    @Value("${noteai.redis.view-key-prefix:noteai:view:}")
    private String viewPrefix;

    public HotNoteRedisService(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /** 记录一次浏览，并更新热度榜 */
    public long recordView(String noteId) {
        Long views = redis.opsForValue().increment(viewPrefix + noteId);
        redis.opsForZSet().incrementScore(hotKey, noteId, 1);
        log.debug("Redis 浏览计数 noteId={} views={}", noteId, views);
        return views == null ? 0 : views;
    }

    public long getViews(String noteId) {
        String v = redis.opsForValue().get(viewPrefix + noteId);
        if (v == null) return 0;
        try {
            return Long.parseLong(v);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /**
     * 保证浏览量严格大于点赞/收藏等互动上限：若当前不足则抬高到 minViews，并同步热度榜。
     */
    public long ensureMinViews(String noteId, long minViews) {
        if (noteId == null || noteId.isBlank() || minViews <= 0) {
            return getViews(noteId);
        }
        long current = getViews(noteId);
        if (current >= minViews) return current;
        redis.opsForValue().set(viewPrefix + noteId, String.valueOf(minViews));
        Double score = redis.opsForZSet().score(hotKey, noteId);
        double base = score == null ? 0 : score;
        // 热度至少跟上浏览差额，避免榜单与浏览脱节
        redis.opsForZSet().incrementScore(hotKey, noteId, (minViews - current));
        if (base == 0 && redis.opsForZSet().score(hotKey, noteId) == null) {
            redis.opsForZSet().add(hotKey, noteId, minViews);
        }
        log.info("补齐浏览量 noteId={} {} -> {}", noteId, current, minViews);
        return minViews;
    }

    public List<HotItem> topHot(int limit) {
        Set<ZSetOperations.TypedTuple<String>> tuples =
                redis.opsForZSet().reverseRangeWithScores(hotKey, 0, Math.max(0, limit - 1));
        List<HotItem> list = new ArrayList<>();
        if (tuples == null) return list;
        for (ZSetOperations.TypedTuple<String> t : tuples) {
            if (t.getValue() == null) continue;
            list.add(new HotItem(t.getValue(), t.getScore() == null ? 0 : t.getScore().longValue()));
        }
        log.info("Redis 热门笔记 top{} size={}", limit, list.size());
        return list;
    }

    /** 下架 / 驳回后从热度榜移除 */
    public void removeFromHot(String noteId) {
        if (noteId == null || noteId.isBlank()) return;
        Long removed = redis.opsForZSet().remove(hotKey, noteId);
        log.info("Redis 移除热门笔记 noteId={} removed={}", noteId, removed);
    }

    public record HotItem(String noteId, long score) {}
}
