package com.example.hotdeal.source.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.example.hotdeal.post.domain.ClassifiedBy;
import com.example.hotdeal.post.domain.Post;
import com.example.hotdeal.post.infrastructure.PostRepository;
import com.example.hotdeal.setting.application.SettingService;
import com.example.hotdeal.setting.domain.SettingKey;
import com.example.hotdeal.source.application.PollResult.Status;
import com.example.hotdeal.source.domain.PollFailure;
import com.example.hotdeal.source.domain.Source;
import com.example.hotdeal.source.infrastructure.SourceRepository;
import com.example.hotdeal.support.Fixtures;
import com.example.hotdeal.support.IntegrationTest;
import com.example.hotdeal.support.StubHttpServer;

/**
 * 요청 → 파싱 → 분류 → 저장 → 일정 갱신 전체 흐름. 루리웹 대신 로컬 서버가 샘플 페이지를 돌려준다.
 * 운영과 같이 트랜잭션 밖에서 실행해 실제 커밋·락 동작을 확인한다. 그래서 테스트마다 직접 정리한다.
 */
@IntegrationTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class SourcePollerTest {

    private static final String CODE = "RULIWEB";
    private static final String PATH = "/ruliweb";
    private static final String HTML = "text/html; charset=UTF-8";
    private static final int FIXTURE_POST_COUNT = 28;
    private static final int BASE_INTERVAL_SEC = 60;
    private static final long FOOD_CATEGORY_ID = 4L;

    StubHttpServer server;

    @Autowired
    SourcePoller poller;

    @Autowired
    SourceRepository sourceRepository;

    @Autowired
    PostRepository postRepository;

    @Autowired
    JdbcClient jdbcClient;

    @Autowired
    Clock clock;

    @Autowired
    SettingService settingService;

    long sourceId;
    String originalUrl;
    int originalMaxRecoveryPages;

    @BeforeEach
    void pointSourceToStub() {
        server = StubHttpServer.start();
        Source source = sourceRepository.findByCode(CODE).orElseThrow();
        sourceId = source.getId();
        originalUrl = source.getUrl();
        originalMaxRecoveryPages = source.getMaxRecoveryPages();
        updateSource("url = ?", server.url(PATH));
        settingService.set(SettingKey.POLLING_RECOVERY_PAGE_DELAY_MILLIS, "0");
    }

    @AfterEach
    void cleanUp() {
        server.close();
        jdbcClient.sql("DELETE FROM posts").update();
        jdbcClient.sql("DELETE FROM settings").update();
        // 행을 지우면 안 된다: ShedLock은 한 번 만든 락 행을 기억하고 이후 UPDATE만 하므로, 지우면 다시 락을 못 잡는다
        jdbcClient.sql("UPDATE shedlock SET lock_until = UTC_TIMESTAMP(3) - INTERVAL 1 SECOND").update();
        jdbcClient.sql("DELETE FROM source_categories WHERE status = 'UNMAPPED'").update();
        updateSource("""
                url = ?, enabled = TRUE, current_interval_sec = base_interval_sec,
                consecutive_failures = 0, next_poll_at = NULL, max_recovery_pages = ?""",
                originalUrl, originalMaxRecoveryPages);
    }

    @Test
    @DisplayName("누락 복구: 1페이지가 전부 새 글이면 다음 페이지를 읽고, 본 글이 나온 페이지에서 멈춘다 (#10)")
    void recoversUntilSeenPost() {
        // given: 장애 전에 100~91번을 봤다
        seenPosts(100, 91);
        // 멈춘 사이 130~101번이 올라와 1~3페이지를 채웠고, 3페이지 끝에 본 글(100~96)이 있다
        serve(PATH, ruliwebPage(130, 121));
        serve(PATH + "?page=2", ruliwebPage(120, 111));
        serve(PATH + "?page=3", ruliwebPage(110, 96));
        serve(PATH + "?page=4", ruliwebPage(95, 86));

        // when
        PollResult result = poller.pollIfDue(sourceId, CODE);

        // then
        assertThat(result).isEqualTo(new PollResult(Status.SUCCEEDED, null, 30));
        assertThat(server.hits(PATH + "?page=3")).isEqualTo(1);
        assertThat(server.hits(PATH + "?page=4")).isZero();
        assertThat(postRepository.findBySourceIdAndExternalId(sourceId, "101")).isPresent();
    }

    @Test
    @DisplayName("누락 복구: 처음 수집하는 소스는 1페이지가 전부 새 글이어도 다음 페이지를 읽지 않는다")
    void noRecoveryOnFirstCollection() {
        // given
        serve(PATH, ruliwebPage(30, 21));
        serve(PATH + "?page=2", ruliwebPage(20, 11));

        // when
        poller.pollIfDue(sourceId, CODE);

        // then
        assertThat(server.hits(PATH + "?page=2")).isZero();
        assertThat(postRepository.count()).isEqualTo(10);
    }

    @Test
    @DisplayName("누락 복구: 1페이지에 본 글이 있으면(평소 폴링) 다음 페이지를 읽지 않는다")
    void noRecoveryWhenFirstPageHasSeenPost() {
        // given
        seenPosts(100, 91);
        serve(PATH, ruliwebPage(105, 96));
        serve(PATH + "?page=2", ruliwebPage(95, 86));

        // when
        PollResult result = poller.pollIfDue(sourceId, CODE);

        // then
        assertThat(result.newPostCount()).isEqualTo(5);
        assertThat(server.hits(PATH + "?page=2")).isZero();
    }

    @Test
    @DisplayName("누락 복구: 본 글이 안 나와도 최대 복구 페이지 수까지만 읽는다")
    void stopsAtMaxRecoveryPages() {
        // given: 1페이지 + 2장까지
        seenPosts(100, 91);
        updateSource("max_recovery_pages = 2");
        serve(PATH, ruliwebPage(160, 151));
        serve(PATH + "?page=2", ruliwebPage(150, 141));
        serve(PATH + "?page=3", ruliwebPage(140, 131));
        serve(PATH + "?page=4", ruliwebPage(130, 121));

        // when
        PollResult result = poller.pollIfDue(sourceId, CODE);

        // then
        assertThat(result).isEqualTo(new PollResult(Status.SUCCEEDED, null, 30));
        assertThat(server.hits(PATH + "?page=4")).isZero();
    }

    @Test
    @DisplayName("누락 복구 중 차단되면 받은 페이지까지 저장하고 간격을 늘린다")
    void blockedDuringRecovery() {
        // given
        seenPosts(100, 91);
        serve(PATH, ruliwebPage(130, 121));
        server.respond(PATH + "?page=2", 430, "", HTML);

        // when
        PollResult result = poller.pollIfDue(sourceId, CODE);

        // then
        assertThat(result).isEqualTo(new PollResult(Status.FAILED, PollFailure.BLOCKED, 10));
        assertThat(postRepository.findBySourceIdAndExternalId(sourceId, "130")).isPresent();
        assertThat(source().getCurrentIntervalSec()).isEqualTo(BASE_INTERVAL_SEC * 2);
    }

    /** 장애 전 폴링으로 본 글을 만든다. */
    private void seenPosts(int fromId, int toId) {
        serve(PATH, ruliwebPage(fromId, toId));
        poller.pollIfDue(sourceId, CODE);
        makeDue();
    }

    private void serve(String pathAndQuery, String body) {
        server.respond(pathAndQuery, 200, body, HTML);
    }

    /** 루리웹 모바일 목록 형식의 최소 페이지. 글번호 fromId → toId 내림차순. */
    private static String ruliwebPage(int fromId, int toId) {
        StringBuilder html = new StringBuilder("<html><body><table>");
        for (int id = fromId; id >= toId; id--) {
            html.append("""
                    <tr class="table_body default_list blocktarget"><td class="subject block">
                    <a class="cate_label" href="https://m.ruliweb.com/market/board/1020?cate=12">[음식]</a>
                    <a class="subject_link deco" href="https://m.ruliweb.com/market/board/1020/read/%d?">글 %d</a>
                    <span class="time">2026.11.27</span></td></tr>
                    """.formatted(id, id));
        }
        return html.append("</table></body></html>").toString();
    }

    @Test
    @DisplayName("폴링 때가 된 소스를 요청해 글을 분류·저장하고, 다음 폴링을 기본 주기 뒤로 잡는다")
    void pollsAndSaves() {
        // given
        server.respond(PATH, 200, Fixtures.read("ruliweb-list.html"), HTML);
        Instant before = clock.instant();

        // when
        PollResult result = poller.pollIfDue(sourceId, CODE);

        // then
        assertThat(result).isEqualTo(new PollResult(Status.SUCCEEDED, null, FIXTURE_POST_COUNT));
        Post food = postRepository.findBySourceIdAndExternalId(sourceId, "109450").orElseThrow();
        assertThat(food.getCategoryId()).isEqualTo(FOOD_CATEGORY_ID);
        assertThat(food.getClassifiedBy()).isEqualTo(ClassifiedBy.SOURCE_CATEGORY);

        Source source = source();
        assertThat(source.getConsecutiveFailures()).isZero();
        assertThat(source.getCurrentIntervalSec()).isEqualTo(BASE_INTERVAL_SEC);
        assertThat(source.getNextPollAt())
                .isBetween(before.plusSeconds(BASE_INTERVAL_SEC).truncatedTo(ChronoUnit.MILLIS),
                        clock.instant().plusSeconds(BASE_INTERVAL_SEC));
    }

    @Test
    @DisplayName("다음 주기에 같은 목록이면 새 글은 0건이다")
    void secondPollFindsNothingNew() {
        // given
        server.respond(PATH, 200, Fixtures.read("ruliweb-list.html"), HTML);
        poller.pollIfDue(sourceId, CODE);
        makeDue();

        // when
        PollResult second = poller.pollIfDue(sourceId, CODE);

        // then
        assertThat(second.status()).isEqualTo(Status.SUCCEEDED);
        assertThat(second.newPostCount()).isZero();
        assertThat(postRepository.count()).isEqualTo(FIXTURE_POST_COUNT);
    }

    @Test
    @DisplayName("락을 잡고 다시 보니 다른 서버가 이미 폴링했으면(다음 시각이 미래) 요청하지 않는다")
    void notDueAfterLock() {
        // given
        updateSource("next_poll_at = UTC_TIMESTAMP(6) + INTERVAL 1 MINUTE");

        // when
        PollResult result = poller.pollIfDue(sourceId, CODE);

        // then
        assertThat(result.status()).isEqualTo(Status.SKIPPED_NOT_DUE);
        assertThat(server.hits(PATH)).isZero();
    }

    @Test
    @DisplayName("관리자가 끈 소스는 요청하지 않는다")
    void disabled() {
        // given
        updateSource("enabled = FALSE");

        // when
        PollResult result = poller.pollIfDue(sourceId, CODE);

        // then
        assertThat(result.status()).isEqualTo(Status.SKIPPED_NOT_DUE);
        assertThat(server.hits(PATH)).isZero();
    }

    @Test
    @DisplayName("다른 서버가 같은 소스의 락을 잡고 있으면 요청하지 않는다 (ShedLock)")
    void lockedByOtherServer() {
        // given
        jdbcClient.sql("""
                        INSERT INTO shedlock (name, lock_until, locked_at, locked_by)
                        VALUES ('poll-source-RULIWEB', UTC_TIMESTAMP(3) + INTERVAL 5 MINUTE, UTC_TIMESTAMP(3), 'other')
                        ON DUPLICATE KEY UPDATE lock_until = VALUES(lock_until), locked_by = VALUES(locked_by)
                        """)
                .update();

        // when
        PollResult result = poller.pollIfDue(sourceId, CODE);

        // then
        assertThat(result.status()).isEqualTo(Status.SKIPPED_LOCKED);
        assertThat(server.hits(PATH)).isZero();
    }

    @Test
    @DisplayName("폴링이 끝나면 락을 바로 풀어 다음 주기에 다른 서버도 폴링할 수 있다")
    void lockReleasedAfterPoll() {
        // given
        server.respond(PATH, 200, Fixtures.read("ruliweb-list.html"), HTML);

        // when
        poller.pollIfDue(sourceId, CODE);

        // then
        Boolean released = jdbcClient.sql(
                        "SELECT lock_until <= UTC_TIMESTAMP(3) FROM shedlock WHERE name = 'poll-source-RULIWEB'")
                .query(Boolean.class)
                .single();
        assertThat(released).isTrue();
    }

    @Test
    @DisplayName("403이면 글을 저장하지 않고 간격을 2배로 늘린다")
    void blocked() {
        // given
        server.respond(PATH, 403, "", HTML);

        // when
        PollResult result = poller.pollIfDue(sourceId, CODE);

        // then
        assertThat(result).isEqualTo(new PollResult(Status.FAILED, PollFailure.BLOCKED, 0));
        assertThat(postRepository.count()).isZero();
        assertThat(source().getCurrentIntervalSec()).isEqualTo(BASE_INTERVAL_SEC * 2);
        assertThat(source().getConsecutiveFailures()).isEqualTo(1);
    }

    @Test
    @DisplayName("5xx 첫 실패는 같은 간격으로 다시 시도한다")
    void serverErrorFirstTime() {
        // given
        server.respond(PATH, 503, "", HTML);

        // when
        PollResult result = poller.pollIfDue(sourceId, CODE);

        // then
        assertThat(result.failure()).isEqualTo(PollFailure.TRANSIENT);
        assertThat(source().getCurrentIntervalSec()).isEqualTo(BASE_INTERVAL_SEC);
        assertThat(source().getConsecutiveFailures()).isEqualTo(1);
    }

    @Test
    @DisplayName("5xx가 연속 3회째면 간격을 늘린다")
    void serverErrorThirdTime() {
        // given
        server.respond(PATH, 503, "", HTML);
        updateSource("consecutive_failures = 2");

        // when
        poller.pollIfDue(sourceId, CODE);

        // then
        assertThat(source().getCurrentIntervalSec()).isEqualTo(BASE_INTERVAL_SEC * 2);
        assertThat(source().getConsecutiveFailures()).isEqualTo(3);
    }

    @Test
    @DisplayName("200이지만 읽을 수 없는 페이지(차단 안내 등)는 일시 실패로 본다")
    void unreadablePage() {
        // given
        server.respond(PATH, 200, "<html><body>잠시 후 다시 시도해주세요</body></html>", HTML);

        // when
        PollResult result = poller.pollIfDue(sourceId, CODE);

        // then
        assertThat(result.failure()).isEqualTo(PollFailure.TRANSIENT);
        assertThat(source().getConsecutiveFailures()).isEqualTo(1);
    }

    @Test
    @DisplayName("실패로 늘어난 간격은 성공하면 원래 주기로 돌아온다")
    void recoversAfterSuccess() {
        // given
        updateSource("current_interval_sec = 480, consecutive_failures = 4");
        server.respond(PATH, 200, Fixtures.read("ruliweb-list.html"), HTML);

        // when
        poller.pollIfDue(sourceId, CODE);

        // then
        assertThat(source().getCurrentIntervalSec()).isEqualTo(BASE_INTERVAL_SEC);
        assertThat(source().getConsecutiveFailures()).isZero();
    }

    private void updateSource(String assignments, Object... params) {
        jdbcClient.sql("UPDATE sources SET " + assignments + " WHERE id = " + sourceId).params(params).update();
    }

    private void makeDue() {
        updateSource("next_poll_at = NULL");
    }

    private Source source() {
        return sourceRepository.findById(sourceId).orElseThrow();
    }
}
