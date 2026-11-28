package com.example.hotdeal.source.infrastructure.fetch;

import java.time.Duration;

/** 소스 페이지 요청. 테스트에서 가짜 구현으로 바꿔 끼우려고 인터페이스로 둔다. */
public interface SourceFetcher {

    FetchResult fetch(String url, Duration timeout);
}
