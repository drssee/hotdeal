package com.example.hotdeal.category.domain;

/** 소스 카테고리의 연결 상태. 상태에 따라 글 분류가 달라진다. */
public enum SourceCategoryStatus {
    /** 우리 카테고리에 연결됨. */
    MAPPED,
    /** 처음 본 카테고리, 관리자 연결 대기. 그동안 글은 '기타'로 분류 (#3-2). */
    UNMAPPED,
    /** 수집 제외 (공지 등). 이 카테고리의 글은 저장하지 않음 (#17). */
    IGNORED,
    /** 소스에서 사라진 카테고리. */
    DELETED
}
