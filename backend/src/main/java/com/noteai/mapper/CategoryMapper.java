package com.noteai.mapper;

import com.noteai.entity.Category;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface CategoryMapper {
    @Select("""
            SELECT c.id, c.name, c.description, c.color, c.parent_id, c.created_at,
                   (SELECT COUNT(*) FROM notes n
                    WHERE n.status='published' AND (n.subject_id=c.id OR n.topic_id=c.id)) AS note_count
            FROM categories c
            ORDER BY CASE WHEN c.parent_id IS NULL THEN 0 ELSE 1 END, c.created_at, c.name
            """)
    List<Category> findAll();

    @Select("SELECT id, name, description, color, parent_id, created_at, 0 AS note_count FROM categories WHERE id=#{id}")
    Category findById(String id);

    @Select("SELECT id, name, description, color, parent_id, created_at, 0 AS note_count FROM categories WHERE name=#{name} AND parent_id IS NULL")
    Category findSubjectByName(String name);

    @Select("SELECT id, name, description, color, parent_id, created_at, 0 AS note_count FROM categories WHERE name=#{name} AND parent_id=#{parentId}")
    Category findTopicByName(@Param("name") String name, @Param("parentId") String parentId);

    @Select("""
            SELECT id FROM categories
            WHERE name=#{name}
              AND IFNULL(parent_id,'') = IFNULL(#{parentId},'')
              AND id <> IFNULL(#{excludeId},'')
            LIMIT 1
            """)
    String findDuplicate(@Param("name") String name,
                         @Param("parentId") String parentId,
                         @Param("excludeId") String excludeId);

    @Insert("INSERT INTO categories(id,name,description,color,parent_id,created_at) VALUES(#{id},#{name},#{description},#{color},#{parentId},#{createdAt})")
    int insert(Category category);

    @Update("UPDATE categories SET name=#{name}, description=#{description}, color=#{color} WHERE id=#{id}")
    int update(Category category);

    @Select("SELECT COUNT(*) FROM categories WHERE parent_id=#{id}")
    int countChildren(String id);

    @Select("SELECT COUNT(*) FROM notes WHERE subject_id=#{id} OR topic_id=#{id}")
    int countNotes(String id);

    @Delete("DELETE FROM categories WHERE id=#{id}")
    int delete(String id);

    @Select("SELECT COUNT(*) FROM categories WHERE parent_id IS NULL")
    int countSubjects();
}
