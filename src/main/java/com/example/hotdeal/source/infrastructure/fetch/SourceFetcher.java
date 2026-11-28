package com.example.hotdeal.source.infrastructure.fetch;

import java.time.Duration;

public interface SourceFetcher {

    FetchResult fetch(String url, Duration timeout);
}
