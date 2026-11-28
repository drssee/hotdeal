package com.example.hotdeal.source.infrastructure.fetch;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.example.hotdeal.source.infrastructure.fetch.FetchResult.Blocked;
import com.example.hotdeal.source.infrastructure.fetch.FetchResult.Failed;
import com.example.hotdeal.source.infrastructure.fetch.FetchResult.Fetched;
import com.example.hotdeal.support.StubHttpServer;

/** HTTP 요청 결과를 성공 / 차단 / 실패로 나누는지 확인 (로컬 가짜 서버). */
class HttpSourceFetcherTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(2);

    private final StubHttpServer server = StubHttpServer.start();
    private final HttpSourceFetcher fetcher = new HttpSourceFetcher();

    @AfterEach
    void tearDown() {
        fetcher.close();
        server.close();
    }

    @Test
    @DisplayName("200이면 본문을 Content-Type 문자셋으로 읽는다")
    void fetched() {
        server.respond("/list", 200, "<p>에어팟 프로2</p>", "text/html; charset=UTF-8");

        FetchResult result = fetcher.fetch(server.url("/list"), TIMEOUT);

        assertThat(result).isEqualTo(new Fetched("<p>에어팟 프로2</p>"));
    }

    @ParameterizedTest(name = "HTTP {0}")
    @DisplayName("403·429·430(펨코 차단)은 차단으로 구분한다")
    @ValueSource(ints = {403, 429, 430})
    void blocked(int status) {
        server.respond("/list", status, "", "text/html");

        assertThat(fetcher.fetch(server.url("/list"), TIMEOUT)).isEqualTo(new Blocked(status));
    }

    @ParameterizedTest(name = "HTTP {0}")
    @DisplayName("그 밖의 오류 응답은 일시 실패다")
    @ValueSource(ints = {500, 502, 503, 404})
    void failedStatus(int status) {
        server.respond("/list", status, "", "text/html");

        assertThat(fetcher.fetch(server.url("/list"), TIMEOUT)).isEqualTo(new Failed("HTTP " + status));
    }

    @Test
    @DisplayName("제한 시간 안에 응답이 없으면 기다리지 않고 일시 실패로 끝낸다")
    void timeout() {
        server.respondSlowly("/slow", Duration.ofSeconds(5));

        long started = System.nanoTime();
        FetchResult result = fetcher.fetch(server.url("/slow"), Duration.ofMillis(500));
        Duration elapsed = Duration.ofNanos(System.nanoTime() - started);

        assertThat(result).isInstanceOf(Failed.class);
        assertThat(((Failed) result).reason()).startsWith("timeout");
        assertThat(elapsed).isLessThan(Duration.ofSeconds(3));
    }

    @Test
    @DisplayName("연결할 수 없으면 예외 없이 일시 실패다")
    void connectionRefused() {
        String url = server.url("/list");
        server.close();

        assertThat(fetcher.fetch(url, TIMEOUT)).isInstanceOf(Failed.class);
    }
}
