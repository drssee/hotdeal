package com.example.hotdeal.category.domain;

import com.example.hotdeal.post.domain.ClassifiedBy;

/**
 * 글 분류 결과.
 *
 * @param sourceCategoryId 소스에 카테고리가 없으면 null (뽐뿌)
 */
public record Classification(Long sourceCategoryId, long categoryId, ClassifiedBy classifiedBy) {

    public static Classification mapped(long sourceCategoryId, long categoryId) {
        return new Classification(sourceCategoryId, categoryId, ClassifiedBy.SOURCE_CATEGORY);
    }

    public static Classification etc(Long sourceCategoryId) {
        return new Classification(sourceCategoryId, Category.ETC_ID, ClassifiedBy.FALLBACK_ETC);
    }
}
