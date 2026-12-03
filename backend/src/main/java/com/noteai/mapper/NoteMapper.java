package com.noteai.mapper;

import com.noteai.entity.Note;
import org.apache.ibatis.annotations.*;

import java.util.List;
import java.util.Map;

@Mapper
public interface NoteMapper {
    List<Note> search(Map<String, Object> params);

    int countSearch(Map<String, Object> params);

    @Select("""
            SELECT n.*,
                   u.nickname AS author_name, u.avatar AS author_avatar,
                   s.name AS subject_name, t.name AS topic_name
            FROM notes n
            JOIN users u ON u.id = n.author_id
            JOIN categories s ON s.id = n.subject_id
            JOIN categories t ON t.id = n.topic_id
            WHERE n.id = #{id}
            """)
    Note findById(String id);

    @Insert("""
            INSERT INTO notes(id,title,summary,cover,content,author_id,subject_id,topic_id,
                              is_public,status,likes,favorites,created_at,updated_at)
            VALUES(#{id},#{title},#{summary},#{cover},#{content},#{authorId},#{subjectId},#{topicId},
                   #{isPublic},#{status},#{likes},#{favorites},#{createdAt},#{updatedAt})
            """)
    int insert(Note note);

    @Update("""
            UPDATE notes SET title=#{title}, summary=#{summary}, cover=#{cover}, content=#{content},
              subject_id=#{subjectId}, topic_id=#{topicId}, is_public=#{isPublic}, status=#{status},
              reject_reason=#{rejectReason}, updated_at=#{updatedAt}
            WHERE id=#{id}
            """)
    int update(Note note);

    @Update("""
            UPDATE notes SET status=#{status},
              reject_reason=#{rejectReason},
              updated_at=#{updatedAt}
            WHERE id=#{id}
            """)
    int updateStatus(@Param("id") String id,
                     @Param("status") String status,
                     @Param("rejectReason") String rejectReason,
                     @Param("updatedAt") String updatedAt);

    @Select("""
            SELECT n.*,
                   u.nickname AS author_name, u.avatar AS author_avatar,
                   s.name AS subject_name, t.name AS topic_name
            FROM notes n
            JOIN users u ON u.id = n.author_id
            JOIN categories s ON s.id = n.subject_id
            JOIN categories t ON t.id = n.topic_id
            ORDER BY n.updated_at DESC
            """)
    List<Note> findAllForAdmin();

    @Select("SELECT COUNT(*) FROM notes")
    int countAll();

    @Select("SELECT COUNT(*) FROM notes WHERE status = #{status}")
    int countByStatus(String status);

    @Select("""
            SELECT LEFT(created_at, 10) AS day, COUNT(*) AS cnt
            FROM notes
            WHERE LEFT(created_at, 10) >= #{since}
            GROUP BY LEFT(created_at, 10)
            ORDER BY day
            """)
    List<Map<String, Object>> countCreatedByDaySince(@Param("since") String since);

    @Select("""
            SELECT s.name AS name, COUNT(*) AS cnt
            FROM notes n
            JOIN categories s ON s.id = n.subject_id
            WHERE n.status <> 'draft'
            GROUP BY s.id, s.name
            ORDER BY cnt DESC
            """)
    List<Map<String, Object>> countBySubject();

    @Select("""
            SELECT n.*,
                   u.nickname AS author_name, u.avatar AS author_avatar,
                   s.name AS subject_name, t.name AS topic_name
            FROM notes n
            JOIN users u ON u.id = n.author_id
            JOIN categories s ON s.id = n.subject_id
            JOIN categories t ON t.id = n.topic_id
            WHERE n.status = 'published' AND n.is_public = 1
              AND n.id <> #{excludeId}
              AND (n.subject_id = #{subjectId} OR n.topic_id = #{topicId})
            ORDER BY n.updated_at DESC
            LIMIT #{limit}
            """)
    List<Note> findRelatedByCategory(@Param("subjectId") String subjectId,
                                     @Param("topicId") String topicId,
                                     @Param("excludeId") String excludeId,
                                     @Param("limit") int limit);

    @Select("""
            SELECT n.*,
                   u.nickname AS author_name, u.avatar AS author_avatar,
                   s.name AS subject_name, t.name AS topic_name
            FROM notes n
            JOIN users u ON u.id = n.author_id
            JOIN categories s ON s.id = n.subject_id
            JOIN categories t ON t.id = n.topic_id
            WHERE n.status = 'published' AND n.is_public = 1
            ORDER BY n.updated_at DESC
            """)
    List<Note> findAllPublic();

    @Select("""
            SELECT n.*,
                   s.name AS subject_name, t.name AS topic_name
            FROM notes n
            LEFT JOIN categories s ON s.id = n.subject_id
            LEFT JOIN categories t ON t.id = n.topic_id
            WHERE n.status = 'published'
            ORDER BY n.updated_at DESC
            LIMIT #{limit}
            """)
    List<Note> findPublishedForGraph(@Param("limit") int limit);

    @Select("""
            SELECT n.*,
                   s.name AS subject_name, t.name AS topic_name
            FROM notes n
            LEFT JOIN categories s ON s.id = n.subject_id
            LEFT JOIN categories t ON t.id = n.topic_id
            WHERE n.topic_id = #{topicId} AND n.status = 'published'
            ORDER BY n.updated_at DESC
            LIMIT #{limit}
            """)
    List<Note> findPublishedByTopicId(@Param("topicId") String topicId, @Param("limit") int limit);

    @Select("SELECT t.name FROM tags t JOIN note_tags nt ON nt.tag_id=t.id WHERE nt.note_id=#{noteId} ORDER BY t.name")
    List<String> findTags(String noteId);

    @Delete("DELETE FROM note_tags WHERE note_id=#{noteId}")
    int clearTags(String noteId);

    @Select("SELECT id FROM tags WHERE name=#{name}")
    String findTagId(String name);

    @Insert("INSERT INTO tags(id,name) VALUES(#{id},#{name})")
    int insertTag(@Param("id") String id, @Param("name") String name);

    @Insert("INSERT INTO note_tags(note_id,tag_id) VALUES(#{noteId},#{tagId})")
    int linkTag(@Param("noteId") String noteId, @Param("tagId") String tagId);

    @Select("SELECT COUNT(*) FROM note_likes WHERE note_id=#{noteId} AND user_id=#{userId}")
    int hasLiked(@Param("noteId") String noteId, @Param("userId") String userId);

    @Insert("INSERT INTO note_likes(note_id,user_id,created_at) VALUES(#{noteId},#{userId},#{createdAt})")
    int insertLike(@Param("noteId") String noteId, @Param("userId") String userId, @Param("createdAt") String createdAt);

    @Delete("DELETE FROM note_likes WHERE note_id=#{noteId} AND user_id=#{userId}")
    int deleteLike(@Param("noteId") String noteId, @Param("userId") String userId);

    @Select("SELECT COUNT(*) FROM note_favorites WHERE note_id=#{noteId} AND user_id=#{userId}")
    int hasFavorited(@Param("noteId") String noteId, @Param("userId") String userId);

    @Insert("INSERT INTO note_favorites(note_id,user_id,created_at) VALUES(#{noteId},#{userId},#{createdAt})")
    int insertFavorite(@Param("noteId") String noteId, @Param("userId") String userId, @Param("createdAt") String createdAt);

    @Delete("DELETE FROM note_favorites WHERE note_id=#{noteId} AND user_id=#{userId}")
    int deleteFavorite(@Param("noteId") String noteId, @Param("userId") String userId);

    @Update("UPDATE notes SET likes = GREATEST(0, IFNULL(likes,0) + #{delta}) WHERE id=#{id}")
    int adjustLikes(@Param("id") String id, @Param("delta") int delta);

    @Update("UPDATE notes SET favorites = GREATEST(0, IFNULL(favorites,0) + #{delta}) WHERE id=#{id}")
    int adjustFavorites(@Param("id") String id, @Param("delta") int delta);

    @Select("SELECT likes FROM notes WHERE id=#{id}")
    Integer getLikes(String id);

    @Select("SELECT favorites FROM notes WHERE id=#{id}")
    Integer getFavorites(String id);
}
