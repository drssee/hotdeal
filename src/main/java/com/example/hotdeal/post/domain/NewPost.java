package com.example.hotdeal.post.domain;

import java.time.Instant;

/**
 * 수집·분류를 마치고 저장하려는 글.
 *
 * @param price            가격을 못 뽑으면 null (#3: 가격 조건 구독에는 보내지 않음)
 * @param sourceCategoryId 소스에 카테고리가 없으면 null (뽐뿌)
 * @param postedAt         분 단위 작성 시각을 못 뽑으면 null (#14)
 */
public record NewPost(
        long sourceId,
        String externalId,
        String title,
        Long price,
        String url,
        Long sourceCategoryId,
        long categoryId,
        ClassifiedBy classifiedBy,
        Instant postedAt) {

    public String contentHash() {
        return ContentHash.of(title, price);
    }
}
