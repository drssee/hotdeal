package com.example.hotdeal.source.application;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.example.hotdeal.post.application.PostService.SavedPost;
import com.example.hotdeal.post.infrastructure.PostRepository;
import com.example.hotdeal.setting.application.SettingService;
import com.example.hotdeal.setting.domain.SettingKey;
import com.example.hotdeal.source.domain.ParsedPost;
import com.example.hotdeal.source.domain.PollFailure;
import com.example.hotdeal.source.domain.Source;
import com.example.hotdeal.source.infrastructure.SourceRepository;
import com.example.hotdeal.source.infrastructure.fetch.FetchResult;
import com.example.hotdeal.source.infrastructure.fetch.SourceFetcher;
import com.example.hotdeal.source.infrastructure.parser.PostListParser;
import com.example.hotdeal.source.infrastructure.parser.SourceParseException;

import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockingTaskExecutor;
import net.javacrumbs.shedlock.core.LockingTaskExecutor.TaskResult;

/**
 * 소스 1개 폴링 (#4). 같은 소스는 서버가 여러 대여도 한 곳에서만 요청하도록 소스별 ShedLock을 잡는다.
 * 중복 요청은 #2 Unique로 중복 저장은 안 되지만, 요청량이 늘어 차단 위험이 커진다.
 */
@Service
public class SourcePoller {

    private static final Logger log = LoggerFactory.getLogger(SourcePoller.class);

    private static final String LOCK_NAME_PREFIX = "poll-source-";

    private final SourceRepository sourceRepository;
    private final PostRepository postRepository;
    private final SourceFetcher sourceFetcher;
    // 소스 코드 → 파서. 관리자가 DB에 소스를 추가할 수 있어 파서가 없는 소스도 있을 수 있다
    private final Map<String, PostListParser> parsersBySourceCode;
    private final PollRecorder pollRecorder;
    private final LockingTaskExecutor lockingTaskExecutor;
    private final SettingService settingService;
    private final Clock clock;

    public SourcePoller(SourceRepository sourceRepository, PostRepository postRepository, SourceFetcher sourceFetcher,
                        List<PostListParser> parsers, PollRecorder pollRecorder,
                        LockingTaskExecutor lockingTaskExecutor, SettingService settingService, Clock clock) {
        this.sourceRepository = sourceRepository;
        this.postRepository = postRepository;
        this.sourceFetcher = sourceFetcher;
        // 같은 소스 코드 파서가 둘이면 어느 쪽을 쓸지 모르므로 toUnmodifiableMap이 시작 시점에 실패시킨다
        this.parsersBySourceCode = parsers.stream()
                .collect(Collectors.toUnmodifiableMap(PostListParser::sourceCode, Function.identity()));
        this.pollRecorder = pollRecorder;
        this.lockingTaskExecutor = lockingTaskExecutor;
        this.settingService = settingService;
        this.clock = clock;
    }

    /**
     * 소스 1개 폴링의 입구. PollingScheduler가 별도 스레드에서 호출한다.
     * <p>
     * 서버가 여러 대면 같은 소스를 동시에 폴링하려 할 수 있다. 사이트 요청이 2배가 되면 차단 위험이 커지므로
     * DB shedlock 테이블의 소스별 락(poll-source-RULIWEB 등)을 잡은 서버만 {@link #pollIfStillDue}를 실행한다.
     * 락을 못 잡으면 기다리지 않고 바로 건너뛴다 (SKIPPED_LOCKED).
     */
    public PollResult pollIfDue(long sourceId, String sourceCode) {
        // 1. 락 설정: 이름 = 소스별, 최대 보유 시간 = settings 값(기본 300초)
        //    최대 보유 시간은 폴링 중 서버가 죽었을 때 락이 자동으로 풀리기까지의 시간이다 (정상이면 끝나자마자 푼다)
        Duration lockAtMostFor = Duration.ofSeconds(settingService.getInt(SettingKey.POLLING_LOCK_AT_MOST_SECONDS));
        // lockAtLeastFor = 0: 끝나면 바로 푼다. 다른 서버의 연속 폴링은 락 안의 일정 재확인이 막는다
        LockConfiguration lock = new LockConfiguration(
                clock.instant(), LOCK_NAME_PREFIX + sourceCode, lockAtMostFor, Duration.ZERO);

        // 2. 락 시도 → 잡으면 pollIfStillDue 실행 후 락 해제, 못 잡으면 실행하지 않음
        //    (Throwable을 던질 수 있는 ShedLock API라 checked 예외만 감싸서 다시 던진다)
        TaskResult<PollResult> result;
        try {
            result = lockingTaskExecutor.executeWithLock(() -> pollIfStillDue(sourceId), lock);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
        return result.wasExecuted() ? result.getResult() : PollResult.skippedLocked();
    }

    /**
     * 폴링 본체. 락을 잡은 서버만 실행한다.
     * <pre>
     * 1. 일정 재확인   다른 서버가 방금 끝냈으면 건너뜀
     * 2. 파서 찾기     소스 코드 → 파서
     * 3. 1페이지 요청  사이트 요청 + 파싱 (실패하면 백오프 기록 후 끝)
     * 4. 누락 복구     1페이지가 전부 새 글이면 다음 페이지도 읽음
     * 5. 저장          분류 → 새 글 저장 → 다음 일정 (한 트랜잭션)
     * </pre>
     * 사이트 요청(3, 4)은 트랜잭션 밖에서 한다. 응답을 기다리는 동안 DB 커넥션을 붙잡지 않기 위해서다.
     */
    private PollResult pollIfStillDue(long sourceId) {
        // 1. 일정 재확인
        //    tick()이 소스 목록을 읽은 뒤 이 서버가 락을 잡기까지의 사이에, 다른 서버가 폴링을 끝내고 락을 풀었을 수 있다.
        //    그러면 락은 잡히지만 들고 있는 정보는 옛날 것이므로 DB에서 최신 next_poll_at을 다시 읽어 확인한다
        Source source = sourceRepository.findById(sourceId).orElse(null);
        if (source == null || !source.isDue(clock.instant())) {
            return PollResult.skippedNotDue();
        }

        // 2. 파서 찾기. 관리자가 DB에 소스만 추가하고 파서 코드가 없으면 실패로 기록 (간격이 늘어 로그 폭주를 막음)
        PostListParser parser = parsersBySourceCode.get(source.getCode());
        if (parser == null) {
            log.error("파서가 없는 소스: {}", source.getCode());
            return fail(source, PollFailure.TRANSIENT);
        }

        // 3. 1페이지 요청. 차단(403·429·430)이면 BLOCKED, 그 외 실패는 TRANSIENT로 백오프 기록 후 끝
        PageResult firstPage = fetchPage(source, parser, source.getUrl());
        if (firstPage.failure() != null) {
            return fail(source, firstPage.failure());
        }

        // 4. 누락 복구. 필요 없으면 1페이지 글만 그대로 돌려준다
        Pages pages = withRecoveryPages(source, parser, firstPage.posts());

        // 5. 저장: 분류 → 새 글 저장 → 다음 일정 반영 (PollRecorder에서 한 트랜잭션)
        //    누락 복구 중 실패했으면 pages.failure()가 있다: 받은 글은 저장하고, 일정에는 실패(백오프)를 반영
        try {
            List<SavedPost> saved = pollRecorder.record(source.getId(), pages.posts(), pages.failure());
            log.info("소스 폴링 {}: {}페이지, 목록 {}건, 새 글 {}건",
                    source.getCode(), pages.pageCount(), pages.posts().size(), saved.size());
            return pages.failure() == null
                    ? PollResult.succeeded(saved.size())
                    : PollResult.failed(pages.failure(), saved.size());
        } catch (RuntimeException e) {
            // 저장 트랜잭션이 롤백돼 다음 일정도 같이 취소됐다. 그대로 두면 next_poll_at이 지난 시각으로 남아
            // 5초 뒤 틱에 바로 또 요청하게 되므로, 새 트랜잭션으로 실패를 따로 기록해 백오프를 건다
            log.error("소스 폴링 결과 저장 실패 {}", source.getCode(), e);
            return fail(source, PollFailure.TRANSIENT);
        }
    }

    /**
     * 누락 복구 (#10). 1페이지가 전부 처음 보는 글이면, 멈춘 사이 밀려난 글이 2페이지 이후에 있을 수 있다.
     * 본 글이 나오는 페이지까지(최대 max_recovery_pages장 더) 읽는다.
     * 처음 수집하는 소스는 1페이지가 당연히 전부 새 글이므로 넘기지 않는다 (오래된 글을 몰아 요청할 이유가 없음).
     * 중간에 막히면 받은 데까지만 저장한다: 다음 주기 1페이지에는 본 글이 있어 그 뒤 글은 복구되지 않는다 (최선 노력).
     */
    private Pages withRecoveryPages(Source source, PostListParser parser, List<ParsedPost> firstPage) {
        List<ParsedPost> collected = new ArrayList<>(firstPage);

        // 다음 페이지를 읽지 않는 경우 → 1페이지만 돌려줌
        //  - 복구 페이지 수가 0 (뽐뿌 RSS처럼 다음 페이지가 없는 소스)
        //  - 이 소스 글을 한 번도 저장한 적 없음 (처음 수집)
        //  - 1페이지에 이미 본 글이 있음 (밀려난 글 없음 = 평소 상황)
        if (source.getMaxRecoveryPages() <= 0
                || !postRepository.existsBySourceId(source.getId())
                || !allUnseen(source, firstPage)) {
            return new Pages(collected, null, 1);
        }

        // 2페이지부터 최대 (1 + max_recovery_pages)페이지까지, 본 글이 나올 때까지 읽는다
        int lastPage = 1 + source.getMaxRecoveryPages();
        for (int page = 2; page <= lastPage; page++) {
            var url = parser.pageUrl(source.getUrl(), page);
            if (url.isEmpty()) {
                return new Pages(collected, null, page - 1);
            }

            // 페이지를 연달아 요청하면 차단될 수 있어 사이에 쉰다
            long delayMillis = settingService.getInt(SettingKey.POLLING_RECOVERY_PAGE_DELAY_MILLIS);
            if (delayMillis > 0) {
                try {
                    Thread.sleep(delayMillis);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }

            // 요청 실패 → 지금까지 받은 페이지만 저장하도록 실패와 함께 돌려줌
            // 본 글 발견 → 여기까지가 밀려난 글이므로 멈춤
            PageResult result = fetchPage(source, parser, url.get());
            if (result.failure() != null) {
                log.warn("누락 복구 중단 {}: {}페이지에서 실패, 받은 {}페이지까지 저장", source.getCode(), page, page - 1);
                return new Pages(collected, result.failure(), page - 1);
            }
            collected.addAll(result.posts());
            if (!allUnseen(source, result.posts())) {
                log.info("누락 복구 {}: {}페이지에서 본 글을 찾아 멈춤", source.getCode(), page);
                return new Pages(collected, null, page);
            }
        }
        log.warn("누락 복구 {}: 최대 {}페이지까지 읽었지만 본 글을 찾지 못함, 그 뒤 글은 놓쳤을 수 있음",
                source.getCode(), lastPage);
        return new Pages(collected, null, lastPage);
    }

    /** 목록의 글이 전부 처음 보는 글인지. */
    private boolean allUnseen(Source source, List<ParsedPost> posts) {
        if (posts.isEmpty()) {
            return false;
        }
        List<String> externalIds = posts.stream().map(ParsedPost::externalId).toList();
        return postRepository.findSeenExternalIds(source.getId(), externalIds).isEmpty();
    }

    /**
     * 페이지 1장 요청 후 파싱. 결과는 세 가지:
     * <ul>
     *   <li>성공: 글 목록</li>
     *   <li>BLOCKED: 403·429·430. 요청이 많다는 신호라 바로 간격을 늘린다</li>
     *   <li>TRANSIENT: 5xx·타임아웃·연결 오류·읽을 수 없는 응답. 연속 N회부터 간격을 늘린다</li>
     * </ul>
     */
    private PageResult fetchPage(Source source, PostListParser parser, String url) {
        Duration timeout = Duration.ofSeconds(settingService.getInt(SettingKey.POLLING_HTTP_TIMEOUT_SECONDS));
        return switch (sourceFetcher.fetch(url, timeout)) {
            case FetchResult.Fetched(String body) -> {
                try {
                    yield new PageResult(parser.parse(body), null);
                } catch (SourceParseException e) {
                    // 200 차단 페이지이거나 사이트 구조 변경. 계속되면 간격이 늘어난다
                    log.warn("소스 응답을 읽을 수 없음 {}: {}", source.getCode(), e.getMessage());
                    yield PageResult.failed(PollFailure.TRANSIENT);
                }
            }
            case FetchResult.Blocked(int status) -> {
                log.warn("소스 차단 응답 {}: HTTP {} ({})", source.getCode(), status, url);
                yield PageResult.failed(PollFailure.BLOCKED);
            }
            case FetchResult.Failed(String reason) -> {
                log.warn("소스 요청 실패 {}: {} ({})", source.getCode(), reason, url);
                yield PageResult.failed(PollFailure.TRANSIENT);
            }
        };
    }

    /** 실패를 새 트랜잭션으로 기록한다 → 연속 실패 횟수 +1, 다음 폴링 시각을 늘어난 간격으로 (백오프). */
    private PollResult fail(Source source, PollFailure failure) {
        pollRecorder.recordFailure(source.getId(), failure);
        return PollResult.failed(failure);
    }

    /** 페이지 1장 결과. failure가 있으면 실패. */
    private record PageResult(List<ParsedPost> posts, PollFailure failure) {

        static PageResult failed(PollFailure failure) {
            return new PageResult(List.of(), failure);
        }
    }

    /** 읽은 페이지 전체 결과. */
    private record Pages(List<ParsedPost> posts, PollFailure failure, int pageCount) {
    }
}
