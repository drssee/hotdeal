package com.example.hotdeal.source.infrastructure.fetch;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import com.example.hotdeal.source.infrastructure.fetch.FetchResult.Blocked;
import com.example.hotdeal.source.infrastructure.fetch.FetchResult.Failed;
import com.example.hotdeal.source.infrastructure.fetch.FetchResult.Fetched;

/** 소스 사이트에 GET 요청을 보내고 결과를 성공 / 차단 / 실패로 나눈다. */
@Component
public class HttpSourceFetcher implements SourceFetcher, AutoCloseable {

    // 기본 Java User-Agent는 커뮤니티 사이트에서 바로 차단되는 경우가 많다
    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0 Safari/537.36";
    private static final String ACCEPT_LANGUAGE = "ko-KR,ko;q=0.9";

    // 430: 표준 코드는 아니지만 에펨코리아가 요청 과다 차단에 쓴다 (실제 응답으로 확인)
    private static final Set<Integer> BLOCKED_STATUSES = Set.of(403, 429, 430);
    private static final int SUCCESS_STATUS_CLASS = 2;
    private static final int STATUS_CLASS_DIVISOR = 100;

    private static final Pattern CHARSET = Pattern.compile("charset=\"?([\\w-]+)", Pattern.CASE_INSENSITIVE);

    private final HttpClient httpClient = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    @Override
    public FetchResult fetch(String url, Duration timeout) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(timeout)
                .header("User-Agent", USER_AGENT)
                .header("Accept-Language", ACCEPT_LANGUAGE)
                .GET()
                .build();
        try {
            HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
            int status = response.statusCode();
            if (BLOCKED_STATUSES.contains(status)) {
                return new Blocked(status);
            }
            if (status / STATUS_CLASS_DIVISOR != SUCCESS_STATUS_CLASS) {
                return new Failed("HTTP " + status);
            }
            return new Fetched(new String(response.body(), charsetOf(response)));
        } catch (HttpTimeoutException e) {
            return new Failed("timeout " + timeout.toSeconds() + "s");
        } catch (IOException e) {
            return new Failed(e.getClass().getSimpleName() + ": " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Failed("interrupted");
        }
    }

    /** 응답 헤더의 문자 인코딩. 없거나 모르는 값이면 UTF-8. */
    private static Charset charsetOf(HttpResponse<?> response) {
        return response.headers().firstValue("Content-Type")
                .map(CHARSET::matcher)
                .filter(Matcher::find)
                .map(matcher -> {
                    try {
                        return Charset.forName(matcher.group(1));
                    } catch (IllegalArgumentException e) {
                        return StandardCharsets.UTF_8;
                    }
                })
                .orElse(StandardCharsets.UTF_8);
    }

    @Override
    public void close() {
        httpClient.close();
    }
}
