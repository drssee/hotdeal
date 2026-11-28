package com.example.hotdeal.source.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.function.BooleanSupplier;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mariadb.MariaDBContainer;
import org.testcontainers.utility.DockerImageName;

import com.example.hotdeal.HotdealApplication;
import com.example.hotdeal.support.Fixtures;
import com.example.hotdeal.support.StubHttpServer;

/**
 * 서버 2대가 같은 DB를 쓰며 동시에 폴링해도 소스마다 사이트 요청은 1번만 가는지 확인 (#4 ShedLock).
 * 다른 통합 테스트와 달리 앱을 2개 띄워야 해서 전용 MariaDB 컨테이너와 컨텍스트를 직접 만든다.
 */
@Testcontainers
class MultiServerPollingTest {

    private static final String HTML = "text/html; charset=UTF-8";
    private static final String RSS = "application/rss+xml; charset=UTF-8";
    // 한 서버가 요청을 처리하는 동안 다른 서버가 같은 소스를 시도하도록 응답을 늦춘다
    private static final Duration RESPONSE_DELAY = Duration.ofSeconds(1);
    // 폴링이 끝난 뒤에도 양쪽 서버가 틱을 여러 번 더 돌게 기다린다
    private static final Duration EXTRA_TICKS_WAIT = Duration.ofSeconds(2);
    private static final Duration POLL_TIMEOUT = Duration.ofSeconds(20);

    private static final List<StubSource> SOURCES = List.of(
            new StubSource("RULIWEB", "/ruliweb", "ruliweb-list.html", HTML),
            new StubSource("CLIEN", "/clien", "clien-list.html", HTML),
            new StubSource("FMKOREA", "/fmkorea", "fmkorea-list.html", HTML),
            new StubSource("PPOMPPU", "/ppomppu", "ppomppu-rss.xml", RSS));

    @Container
    static final MariaDBContainer DB = new MariaDBContainer(DockerImageName.parse("mariadb:11.8"))
            .withCommand("--character-set-server=utf8mb4", "--collation-server=utf8mb4_unicode_ci");

    StubHttpServer site;
    JdbcClient jdbc;
    ConfigurableApplicationContext serverA;
    ConfigurableApplicationContext serverB;

    @BeforeEach
    void setUp() {
        // 앱이 뜨자마자 실제 사이트로 폴링하지 않도록, 앱보다 먼저 스키마를 만들고 소스를 꺼 둔다
        Flyway.configure().dataSource(DB.getJdbcUrl(), DB.getUsername(), DB.getPassword()).load().migrate();
        jdbc = JdbcClient.create(new DriverManagerDataSource(DB.getJdbcUrl(), DB.getUsername(), DB.getPassword()));
        site = StubHttpServer.start();
        for (StubSource source : SOURCES) {
            site.respondSlowly(source.path(), Fixtures.read(source.fixture()), source.contentType(), RESPONSE_DELAY);
            jdbc.sql("UPDATE sources SET url = ?, enabled = FALSE, next_poll_at = NULL WHERE code = ?")
                    .params(site.url(source.path()), source.code())
                    .update();
        }
        serverA = startServer();
        serverB = startServer();
    }

    @AfterEach
    void tearDown() {
        serverA.close();
        serverB.close();
        site.close();
    }

    @Test
    @DisplayName("서버 2대가 동시에 폴링해도 소스마다 사이트 요청은 1번만 간다")
    void eachSourceIsRequestedOnceAcrossServers() throws InterruptedException {
        // when: 소스를 한꺼번에 켜면 두 서버의 다음 틱이 거의 동시에 같은 소스를 발견한다
        jdbc.sql("UPDATE sources SET enabled = TRUE").update();
        waitUntil(this::allSourcesPolled, POLL_TIMEOUT);
        Thread.sleep(EXTRA_TICKS_WAIT);

        // then
        for (StubSource source : SOURCES) {
            assertThat(site.hits(source.path())).as(source.code() + " 요청 수").isEqualTo(1);
            assertThat(postCount(source.code())).as(source.code() + " 저장 글 수").isPositive();
        }
    }

    private static ConfigurableApplicationContext startServer() {
        return new SpringApplicationBuilder(HotdealApplication.class)
                .properties(
                        "spring.datasource.url=" + DB.getJdbcUrl(),
                        "spring.datasource.username=" + DB.getUsername(),
                        "spring.datasource.password=" + DB.getPassword(),
                        "spring.docker.compose.enabled=false",
                        "server.port=0",
                        "hotdeal.polling.enabled=true",
                        "hotdeal.polling.tick-interval=PT0.1S")
                .run();
    }

    private boolean allSourcesPolled() {
        return jdbc.sql("SELECT COUNT(*) FROM sources WHERE enabled = TRUE AND next_poll_at IS NULL")
                .query(Integer.class)
                .single() == 0;
    }

    private int postCount(String sourceCode) {
        return jdbc.sql("SELECT COUNT(*) FROM posts p JOIN sources s ON s.id = p.source_id WHERE s.code = ?")
                .param(sourceCode)
                .query(Integer.class)
                .single();
    }

    private static void waitUntil(BooleanSupplier condition, Duration timeout) throws InterruptedException {
        Instant deadline = Instant.now().plus(timeout);
        while (!condition.getAsBoolean()) {
            if (Instant.now().isAfter(deadline)) {
                throw new AssertionError(timeout.toSeconds() + "초 안에 모든 소스가 폴링되지 않음");
            }
            Thread.sleep(100);
        }
    }

    private record StubSource(String code, String path, String fixture, String contentType) {
    }
}
