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

    /** 소스 락을 잡고 폴링한다. 다른 서버가 락을 잡고 있으면 요청하지 않고 건너뛴다. */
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

    /** 락을 잡은 뒤 실행: 일정 재확인 → 1페이지 요청 → 필요하면 다음 페이지(누락 복구) → 저장. */
    private PollResult pollIfStillDue(long sourceId) {
        // 목록을 읽은 뒤 락을 잡기 전에 다른 서버가 폴링을 끝내고 락을 풀었을 수 있어 최신 일정을 다시 읽는다
        Source source = sourceRepository.findById(sourceId).orElse(null);
        if (source == null || !source.isDue(clock.instant())) {
            return PollResult.skippedNotDue();
        }
        PostListParser parser = parsersBySourceCode.get(source.getCode());
        if (parser == null) {
            log.error("파서가 없는 소스: {}", source.getCode());
            return fail(source, PollFailure.TRANSIENT);
        }

        PageResult firstPage = fetchPage(source, parser, source.getUrl());
        if (firstPage.failure() != null) {
            return fail(source, firstPage.failure());
        }
        Pages pages = withRecoveryPages(source, parser, firstPage.posts());

        // 글 저장 + 다음 일정 반영
        try {
            List<SavedPost> saved = pollRecorder.record(source.getId(), pages.posts(), pages.failure());
            log.info("소스 폴링 {}: {}페이지, 목록 {}건, 새 글 {}건",
                    source.getCode(), pages.pageCount(), pages.posts().size(), saved.size());
            return pages.failure() == null
                    ? PollResult.succeeded(saved.size())
                    : PollResult.failed(pages.failure(), saved.size());
        } catch (RuntimeException e) {
            // 저장은 롤백됐다. 일정을 실패로 남기지 않으면 같은 오류로 매 주기 요청을 반복한다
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
        if (source.getMaxRecoveryPages() <= 0
                || !postRepository.existsBySourceId(source.getId())
                || !allUnseen(source, firstPage)) {
            return new Pages(collected, null, 1);
        }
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

    /** 페이지 1장 요청 후 파싱. 실패는 차단 / 일시 실패로 나눈다. */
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

    /** 실패를 기록해 다음 일정에 백오프를 반영한다. */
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
