package com.example.hotdeal.post.domain;

/** 글의 카테고리를 어떻게 정했는지. `기타` 비율을 추적하려고 글마다 남긴다 (#3-1). */
public enum ClassifiedBy {

    /** 소스 카테고리 연결표로 분류. */
    SOURCE_CATEGORY,

    /** 연결이 없거나 소스에 카테고리가 없어 `기타`로 분류. */
    FALLBACK_ETC
}
