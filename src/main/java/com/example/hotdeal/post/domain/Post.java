package com.example.hotdeal.post.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** 저장은 {@code PostInsertRepository}의 충돌 무시 INSERT로만 한다 (#2-1). 엔티티는 조회용. */
@Entity
@Table(name = "posts")
public class Post {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long sourceId;

    @Column(nullable = false, length = 50)
    private String externalId;

    @Column(nullable = false, length = 500)
    private String title;

    private Long price;

    @Column(nullable = false, length = 1000)
    private String url;

    private Long sourceCategoryId;

    @Column(nullable = false)
    private Long categoryId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ClassifiedBy classifiedBy;

    @Column(nullable = false, length = 64, columnDefinition = "char(64)")
    private String contentHash;

    private Instant postedAt;

    @Column(nullable = false)
    private Instant collectedAt;

    protected Post() {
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

    public String getTitle() {
        return title;
    }

    public Long getPrice() {
        return price;
    }

    public String getUrl() {
        return url;
    }

    public Long getSourceCategoryId() {
        return sourceCategoryId;
    }

    public Long getCategoryId() {
        return categoryId;
    }

    public ClassifiedBy getClassifiedBy() {
        return classifiedBy;
    }

    public String getContentHash() {
        return contentHash;
    }

    public Instant getPostedAt() {
        return postedAt;
    }

    public Instant getCollectedAt() {
        return collectedAt;
    }
}
