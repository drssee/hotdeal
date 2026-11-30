package com.example.hotdeal.subscription.domain;

/** 포함 키워드가 여러 개일 때 (#12). 기본은 ALL. */
public enum MatchMode {

    /** 모두 포함 (AND). */
    ALL,

    /** 하나라도 포함 (OR). */
    ANY
}
