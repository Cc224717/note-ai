package com.noteai.entity;

import lombok.Data;

@Data
public class Note {
    private String id;
    private String title;
    private String summary;
    private String cover;
    private String content;
    private String authorId;
    private String subjectId;
    private String topicId;
    private Integer isPublic;
    private String status;
    /** 驳回 / 下架理由，学生端可见 */
    private String rejectReason;
    private Integer likes;
    private Integer favorites;
    private String createdAt;
    private String updatedAt;

    // join fields
    private String authorName;
    private String authorAvatar;
    private String subjectName;
    private String topicName;
}
