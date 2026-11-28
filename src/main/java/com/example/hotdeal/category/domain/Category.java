package com.example.hotdeal.category.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** 우리 서비스의 글 카테고리 (MVP는 대분류만, #17). */
@Entity
@Table(name = "categories")
public class Category {

    /** V1 마이그레이션에서 고정으로 넣는 '기타' 카테고리 (#3). */
    public static final long ETC_ID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long parentId;

    @Column(nullable = false, length = 50)
    private String name;

    protected Category() {
    }

    public Category(Long parentId, String name) {
        this.parentId = parentId;
        this.name = name;
    }

    public boolean isEtc() {
        return id != null && id == ETC_ID;
    }

    public Long getId() {
        return id;
    }

    public Long getParentId() {
        return parentId;
    }

    public String getName() {
        return name;
    }
}
