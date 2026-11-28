package com.example.hotdeal.source.application;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.example.hotdeal.post.application.PostService.SavedPost;
import com.example.hotdeal.setting.application.SettingService;
import com.example.hotdeal.setting.domain.SettingKey;
import com.example.hotdeal.source.domain.ParsedPost;
import com.example.hotdeal.source.domain.PollFailure;
import com.example.hotdeal.source.domain.Source;
import com.example.hotdeal.source.infrastructure.SourceRepository;
import com.example.hotdeal.source.infrastructure.fetch.FetchResult;
import com.example.hotdeal.source.infrastructure.fetch.SourceFetcher;
import com.example.hotdeal.source.infrastructure.parser.PostListParser;
import com.example.hotdeal.source.infrastructure.parser.PostListParsers;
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
    private final SourceFetcher sourceFetcher;
    private final PostListParsers parsers;
    private final PollRecorder pollRecorder;
    private final LockingTaskExecutor lockingTaskExecutor;
    private final SettingService settingService;
    private final Clock clock;

    public SourcePoller(SourceRepository sourceRepository, SourceFetcher sourceFetcher, PostListParsers parsers,
                        PollRecorder pollRecorder, LockingTaskExecutor lockingTaskExecutor,
                        SettingService settingService, Clock clock) {
        this.sourceRepository = sourceRepository;
        this.sourceFetcher = sourceFetcher;
        this.parsers = parsers;
        this.pollRecorder = pollRecorder;
        this.lockingTaskExecutor = lockingTaskExecutor;
        this.settingService = settingService;
        this.clock = clock;
    }

    public PollResult pollIfDue(long sourceId, String sourceCode) {
        Duration lockAtMostFor = Duration.ofSeconds(settingService.getInt(SettingKey.POLLING_LOCK_AT_MOST_SECONDS));
        // lockAtLeastFor = 0: 끝나면 바로 푼다. 다른 서버의 연속 폴링은 락 안의 일정 재확인이 막는다
        LockConfiguration lock = new LockConfiguration(
                clock.instant(), LOCK_NAME_PREFIX + sourceCode, lockAtMostFor, Duration.ZERO);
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

    private PollResult pollIfStillDue(long sourceId) {
        // 락을 기다리는 사이 다른 서버가 이미 폴링했을 수 있어 최신 일정을 다시 읽는다
        Source source = sourceRepository.findById(sourceId).orElse(null);
        if (source == null || !source.isDue(clock.instant())) {
            return PollResult.skippedNotDue();
        }
        Optional<PostListParser> parser = parsers.find(source.getCode());
        if (parser.isEmpty()) {
            log.error("파서가 없는 소스: {}", source.getCode());
            return fail(source, PollFailure.TRANSIENT);
        }
        Duration timeout = Duration.ofSeconds(settingService.getInt(SettingKey.POLLING_HTTP_TIMEOUT_SECONDS));
        FetchResult fetched = sourceFetcher.fetch(source.getUrl(), timeout);
        return switch (fetched) {
            case FetchResult.Fetched(String body) -> save(source, parser.get(), body);
            case FetchResult.Blocked(int status) -> {
                log.warn("소스 차단 응답 {}: HTTP {}", source.getCode(), status);
                yield fail(source, PollFailure.BLOCKED);
            }
            case FetchResult.Failed(String reason) -> {
                log.warn("소스 요청 실패 {}: {}", source.getCode(), reason);
                yield fail(source, PollFailure.TRANSIENT);
            }
        };
    }

    private PollResult save(Source source, PostListParser parser, String body) {
        List<ParsedPost> parsed;
        try {
            parsed = parser.parse(body);
        } catch (SourceParseException e) {
            // 200 차단 페이지이거나 사이트 구조 변경. 계속되면 간격이 늘어난다
            log.warn("소스 응답을 읽을 수 없음 {}: {}", source.getCode(), e.getMessage());
            return fail(source, PollFailure.TRANSIENT);
        }
        try {
            List<SavedPost> saved = pollRecorder.recordSuccess(source.getId(), parsed);
            log.info("소스 폴링 {}: 목록 {}건, 새 글 {}건", source.getCode(), parsed.size(), saved.size());
            return PollResult.succeeded(saved.size());
        } catch (RuntimeException e) {
            // 저장은 롤백됐다. 일정을 실패로 남기지 않으면 같은 오류로 매 주기 요청을 반복한다
            log.error("소스 폴링 결과 저장 실패 {}", source.getCode(), e);
            return fail(source, PollFailure.TRANSIENT);
        }
    }

    private PollResult fail(Source source, PollFailure failure) {
        pollRecorder.recordFailure(source.getId(), failure);
        return PollResult.failed(failure);
    }
}
