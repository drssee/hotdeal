package com.example.hotdeal.subscription.domain;

import com.example.hotdeal.category.domain.Category;

/**
 * 매칭에 필요한 글 정보.
 *
 * @param price 가격을 못 뽑았으면 null
 */
public record MatchablePost(long postId, String title, Long price, long categoryId) {

    public boolean isEtc() {
        return categoryId == Category.ETC_ID;
    }

    /** 공백 제거·소문자로 바꾼 제목. 구독마다 다시 계산하지 않도록 한 번만 만든다. */
    public String normalizedTitle() {
        return Keywords.normalize(title);
    }
}
