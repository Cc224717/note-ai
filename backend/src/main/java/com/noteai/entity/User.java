package com.noteai.entity;

import lombok.Data;

@Data
public class User {
    private String id;
    private String username;
    private String passwordHash;
    private String nickname;
    private String avatar;
    private String role;
    /** normal / disabled */
    private String status;
    private String createdAt;
}
