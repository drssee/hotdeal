package com.example.hotdeal.category.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** 소스 사이트 쪽 카테고리와, 그걸 연결한 우리 카테고리 (#3-2). */
@Entity
@Table(name = "source_categories")
public class SourceCategory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long sourceId;

    /** 소스 쪽 카테고리 ID. 이름이 바뀌어도 연결이 유지되도록 이 값으로 식별한다 (#3-2). */
    @Column(nullable = false, length = 50)
    private String externalId;

    @Column(nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SourceCategoryStatus status;

    private Long categoryId;

    @Column(nullable = false)
    private Instant lastSeenAt;

    protected SourceCategory() {
    }

    public Long getId() {
        return id;
    }

    public Long getSourceId() {
        return sourceId;
    }

    public String getExternalId() {
        return externalId;
    }

    public String getName() {
        return name;
    }

    public SourceCategoryStatus getStatus() {
        return status;
    }

    public Long getCategoryId() {
        return categoryId;
    }

    public Instant getLastSeenAt() {
        return lastSeenAt;
    }
}
