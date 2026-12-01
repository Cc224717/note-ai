package com.noteai.user.service;

import com.noteai.entity.Category;
import com.noteai.mapper.CategoryMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class CategoryService {
    private static final Logger log = LoggerFactory.getLogger(CategoryService.class);
    private static final String[] COLORS = {
            "#1677ff", "#6d28d9", "#0ea5e9", "#10b981", "#f59e0b", "#ef4444", "#ec4899", "#8b5cf6", "#64748b"
    };

    private final CategoryMapper categoryMapper;

    public CategoryService(CategoryMapper categoryMapper) {
        this.categoryMapper = categoryMapper;
    }

    public List<Map<String, Object>> list() {
        return categoryMapper.findAll().stream().map(this::toVo).collect(Collectors.toList());
    }

    public List<Map<String, Object>> tree() {
        List<Category> all = categoryMapper.findAll();
        List<Map<String, Object>> roots = new ArrayList<>();
        for (Category c : all) {
            if (c.getParentId() == null) {
                Map<String, Object> node = toVo(c);
                List<Map<String, Object>> children = all.stream()
                        .filter(x -> c.getId().equals(x.getParentId()))
                        .map(this::toVo)
                        .collect(Collectors.toList());
                node.put("children", children);
                roots.add(node);
            }
        }
        return roots;
    }

    public Map<String, Object> save(Map<String, Object> body) {
        String name = str(body.get("name")).trim();
        if (name.isEmpty()) throw new IllegalArgumentException("名称不能为空");

        String id = str(body.get("id"));
        String description = str(body.get("description")).trim();
        String color = str(body.get("color")).trim();
        String parentId = body.get("parentId") == null || "".equals(str(body.get("parentId")))
                ? null : str(body.get("parentId"));

        if (parentId != null) {
            Category parent = categoryMapper.findById(parentId);
            if (parent == null || parent.getParentId() != null) {
                throw new IllegalArgumentException("所属学科不存在");
            }
        }

        if (categoryMapper.findDuplicate(name, parentId, id.isEmpty() ? null : id) != null) {
            throw new IllegalArgumentException(parentId == null ? "学科名称已存在" : "该学科下已有同名细分");
        }

        if (!id.isEmpty()) {
            Category current = categoryMapper.findById(id);
            if (current == null) throw new IllegalArgumentException("分类不存在");
            current.setName(name);
            current.setDescription(description.isEmpty() ? current.getDescription() : description);
            current.setColor(color.isEmpty() ? current.getColor() : color);
            categoryMapper.update(current);
            log.info("更新分类 id={} name={}", id, name);
            return toVo(categoryMapper.findById(id));
        }

        if (color.isEmpty()) {
            if (parentId != null) {
                Category parent = categoryMapper.findById(parentId);
                color = parent != null ? parent.getColor() : COLORS[0];
            } else {
                color = COLORS[categoryMapper.countSubjects() % COLORS.length];
            }
        }

        Category created = new Category();
        created.setId((parentId == null ? "sub-" : "top-") + UUID.randomUUID().toString().substring(0, 8));
        created.setName(name);
        created.setDescription(description);
        created.setColor(color);
        created.setParentId(parentId);
        created.setCreatedAt(Instant.now().toString());
        created.setNoteCount(0);
        categoryMapper.insert(created);
        log.info("新建分类 id={} name={}", created.getId(), name);
        return toVo(created);
    }

    public Map<String, Object> ensureTopic(String subjectId, String topicName) {
        topicName = topicName == null ? "" : topicName.trim();
        if (topicName.isEmpty()) throw new IllegalArgumentException("细分名称不能为空");
        Category subject = categoryMapper.findById(subjectId);
        if (subject == null || subject.getParentId() != null) throw new IllegalArgumentException("请先选择学科");

        Category existed = categoryMapper.findTopicByName(topicName, subjectId);
        if (existed != null) return toVo(existed);

        Category created = new Category();
        created.setId("top-" + UUID.randomUUID().toString().substring(0, 8));
        created.setName(topicName);
        created.setDescription("");
        created.setColor(subject.getColor());
        created.setParentId(subjectId);
        created.setCreatedAt(Instant.now().toString());
        created.setNoteCount(0);
        categoryMapper.insert(created);
        log.info("确保细分主题 subjectId={} topic={}", subjectId, topicName);
        return toVo(created);
    }

    public void delete(String id) {
        Category target = categoryMapper.findById(id);
        if (target == null) throw new IllegalArgumentException("分类不存在");
        if (target.getParentId() == null && categoryMapper.countChildren(id) > 0) {
            throw new IllegalArgumentException("请先删除该学科下的全部分细主题");
        }
        if (categoryMapper.countNotes(id) > 0) {
            throw new IllegalArgumentException(target.getParentId() == null ? "该学科下仍有笔记，无法删除" : "该细分下仍有笔记，无法删除");
        }
        categoryMapper.delete(id);
        log.info("删除分类 id={}", id);
    }

    private Map<String, Object> toVo(Category c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", c.getId());
        m.put("name", c.getName());
        m.put("description", c.getDescription());
        m.put("color", c.getColor());
        m.put("parentId", c.getParentId());
        m.put("createdAt", c.getCreatedAt());
        m.put("noteCount", c.getNoteCount() == null ? 0 : c.getNoteCount());
        return m;
    }

    private String str(Object o) {
        return o == null ? "" : String.valueOf(o);
    }
}
