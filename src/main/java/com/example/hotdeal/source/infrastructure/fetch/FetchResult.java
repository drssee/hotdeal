package com.example.hotdeal.source.infrastructure.fetch;

/** 소스 요청 결과. 실패도 평소 흐름이라 예외 대신 값으로 돌려준다. */
public sealed interface FetchResult {

    record Fetched(String body) implements FetchResult {
    }

    /** 403·429·430(펨코 차단). */
    record Blocked(int statusCode) implements FetchResult {
    }

    /** 그 외 HTTP 오류, 타임아웃, 연결 오류. reason은 로그용. */
    record Failed(String reason) implements FetchResult {
    }
}
