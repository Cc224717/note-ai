package com.noteai.entity;

import lombok.Data;

@Data
public class Category {
    private String id;
    private String name;
    private String description;
    private String color;
    private String parentId;
    private String createdAt;
    private Integer noteCount;
}
