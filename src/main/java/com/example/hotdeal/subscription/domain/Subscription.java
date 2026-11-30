package com.example.hotdeal.subscription.domain;

import java.util.List;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import com.example.hotdeal.category.domain.Category;

/** 구독 = 카테고리(선택) + 포함 키워드 + 제외 키워드 + 최대 가격 (#3). */
@Entity
@Table(name = "subscriptions")
public class Subscription {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    /** null = 전체 카테고리. */
    private Long categoryId;

    @Column(nullable = false, length = 1000)
    private String includeKeywords;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private MatchMode matchMode;

    @Column(nullable = false, length = 1000)
    private String excludeKeywords;

    private Long maxPrice;

    @Column(nullable = false)
    private boolean enabled;

    protected Subscription() {
    }

    public Subscription(long userId, Long categoryId, String includeKeywords, MatchMode matchMode,
                        String excludeKeywords, Long maxPrice) {
        this.userId = userId;
        this.categoryId = categoryId;
        this.includeKeywords = includeKeywords;
        this.matchMode = matchMode;
        this.excludeKeywords = excludeKeywords;
        this.maxPrice = maxPrice;
        this.enabled = true;
    }

    /**
     * 이 구독이 글에 알림을 받아야 하는지 판단한다. 조건 하나라도 맞지 않으면 false.
     * <pre>
     * 1. 카테고리  기타 글: 카테고리 무시, 대신 포함 키워드가 있어야 함 (#3 기타 글 규칙)
     *             그 외: 구독 카테고리가 전체(null)이거나 글 카테고리와 같아야 함
     * 2. 제외 키워드  하나라도 제목에 있으면 제외
     * 3. 포함 키워드  ALL: 모두 / ANY: 하나 이상. 키워드가 없으면 통과 (카테고리만 구독)
     * 4. 최대 가격    조건이 있으면 가격을 못 뽑은 글은 제외 (#3)
     * </pre>
     *
     * @param normalizedTitle {@link MatchablePost#normalizedTitle()} (글마다 한 번만 계산)
     */
    public boolean matches(MatchablePost post, String normalizedTitle) {
        List<String> includes = Keywords.parse(includeKeywords);

        // 1. 카테고리
        if (post.isEtc()) {
            // 기타 글은 분류가 애매한 글이라 카테고리로 거르지 않고 키워드로만 매칭한다.
            // 단, 키워드 없이 카테고리만 고른 구독("식품 전부")에는 보내지 않는다: 뽐뿌 글 전부가 가게 됨.
            // 전체·기타를 고른 구독은 사용자가 그 범위를 직접 고른 것이므로 키워드가 없어도 받는다.
            boolean categoryOnly = includes.isEmpty() && categoryId != null && categoryId != Category.ETC_ID;
            if (categoryOnly) {
                return false;
            }
        } else if (categoryId != null && categoryId != post.categoryId()) {
            return false;
        }

        // 2. 제외 키워드
        if (Keywords.parse(excludeKeywords).stream().anyMatch(normalizedTitle::contains)) {
            return false;
        }

        // 3. 포함 키워드
        if (!includes.isEmpty()) {
            boolean included = switch (matchMode) {
                case ALL -> includes.stream().allMatch(normalizedTitle::contains);
                case ANY -> includes.stream().anyMatch(normalizedTitle::contains);
            };
            if (!included) {
                return false;
            }
        }

        // 4. 최대 가격
        if (maxPrice != null) {
            return post.price() != null && post.price() <= maxPrice;
        }
        return true;
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public Long getCategoryId() {
        return categoryId;
    }

    public String getIncludeKeywords() {
        return includeKeywords;
    }

    public MatchMode getMatchMode() {
        return matchMode;
    }

    public String getExcludeKeywords() {
        return excludeKeywords;
    }

    public Long getMaxPrice() {
        return maxPrice;
    }

    public boolean isEnabled() {
        return enabled;
    }
}
