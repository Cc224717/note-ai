package com.noteai.mapper;

import com.noteai.entity.User;
import org.apache.ibatis.annotations.*;

import java.util.List;
import java.util.Map;

@Mapper
public interface UserMapper {
    @Select("SELECT id, username, password_hash, nickname, avatar, role, " +
            "IFNULL(status,'normal') AS status, created_at FROM users WHERE username = #{username}")
    User findByUsername(String username);

    @Select("SELECT id, username, password_hash, nickname, avatar, role, " +
            "IFNULL(status,'normal') AS status, created_at FROM users WHERE id = #{id}")
    User findById(String id);

    @Insert("INSERT INTO users(id, username, password_hash, nickname, avatar, role, status, created_at) " +
            "VALUES(#{id}, #{username}, #{passwordHash}, #{nickname}, #{avatar}, #{role}, " +
            "IFNULL(#{status},'normal'), #{createdAt})")
    int insert(User user);

    @Update("UPDATE users SET nickname = #{nickname}, avatar = #{avatar} WHERE id = #{id}")
    int updateProfile(@Param("id") String id, @Param("nickname") String nickname, @Param("avatar") String avatar);

    @Select("""
            SELECT u.id AS id,
                   u.username AS username,
                   u.nickname AS nickname,
                   u.avatar AS avatar,
                   u.role AS role,
                   IFNULL(u.status,'normal') AS status,
                   u.created_at AS createdAt,
                   (SELECT COUNT(*) FROM notes n WHERE n.author_id = u.id) AS noteCount
            FROM users u
            ORDER BY u.created_at DESC
            """)
    List<Map<String, Object>> findAllForAdmin();

    @Update("UPDATE users SET status = #{status} WHERE id = #{id}")
    int updateStatus(@Param("id") String id, @Param("status") String status);

    @Update("UPDATE users SET password_hash = #{passwordHash} WHERE id = #{id}")
    int resetPassword(@Param("id") String id, @Param("passwordHash") String passwordHash);

    @Select("SELECT COUNT(*) FROM users")
    int countAll();

    @Select("SELECT COUNT(*) FROM users WHERE role = 'student'")
    int countStudents();

    @Select("""
            SELECT LEFT(created_at, 10) AS day, COUNT(*) AS cnt
            FROM users
            WHERE LEFT(created_at, 10) >= #{since}
            GROUP BY LEFT(created_at, 10)
            ORDER BY day
            """)
    List<Map<String, Object>> countCreatedByDaySince(@Param("since") String since);
}
