package com.example.hotdeal.source.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.hotdeal.category.application.PostClassifier;
import com.example.hotdeal.category.domain.Classification;
import com.example.hotdeal.post.application.PostService;
import com.example.hotdeal.post.application.PostService.SavedPost;
import com.example.hotdeal.post.domain.NewPost;
import com.example.hotdeal.setting.application.SettingService;
import com.example.hotdeal.setting.domain.SettingKey;
import com.example.hotdeal.source.domain.BackoffPolicy;
import com.example.hotdeal.source.domain.ParsedPost;
import com.example.hotdeal.source.domain.PollFailure;
import com.example.hotdeal.source.domain.Source;
import com.example.hotdeal.source.infrastructure.SourceRepository;

/**
 * 폴링 결과를 DB에 반영한다. HTTP 요청이 끝난 뒤에만 호출되므로 트랜잭션이 사이트 응답을 기다리지 않는다.
 * 글 저장과 다음 폴링 일정은 같은 트랜잭션: 저장이 실패하면 일정도 성공으로 바뀌지 않는다.
 */
@Service
public class PollRecorder {

    // posts.title VARCHAR(500). 한 글이 길다고 폴링 전체가 계속 실패하지 않도록 자른다
    private static final int TITLE_MAX_LENGTH = 500;

    private final SourceRepository sourceRepository;
    private final PostClassifier postClassifier;
    private final PostService postService;
    private final SettingService settingService;
    private final Clock clock;

    public PollRecorder(SourceRepository sourceRepository, PostClassifier postClassifier, PostService postService,
                        SettingService settingService, Clock clock) {
        this.sourceRepository = sourceRepository;
        this.postClassifier = postClassifier;
        this.postService = postService;
        this.settingService = settingService;
        this.clock = clock;
    }

    @Transactional
    public void recordFailure(long sourceId, PollFailure failure) {
        record(sourceId, List.of(), failure);
    }

    /**
     * 받은 글을 저장하고 일정을 반영한다.
     *
     * @param failure 성공이면 null. 누락 복구 중 다음 페이지에서 막혔다면 그 실패:
     *                이미 받은 페이지의 글은 살리고, 차단 신호는 백오프에 반영한다
     */
    @Transactional
    public List<SavedPost> record(long sourceId, List<ParsedPost> parsedPosts, PollFailure failure) {
        Source source = sourceRepository.findById(sourceId).orElseThrow();
        List<NewPost> posts = parsedPosts.stream()
                .map(parsed -> toNewPost(sourceId, parsed))
                .flatMap(Optional::stream)
                .toList();
        List<SavedPost> saved = postService.saveNewPosts(posts);
        Instant now = clock.instant();
        BackoffPolicy policy = backoffPolicy();
        source.applySchedule(failure == null
                ? policy.afterSuccess(source.getBaseIntervalSec(), now)
                : policy.afterFailure(failure, source.getBaseIntervalSec(), source.getCurrentIntervalSec(),
                        source.getConsecutiveFailures(), now));
        return saved;
    }

    /** 수집 제외 카테고리(공지 등) 글은 empty. */
    private Optional<NewPost> toNewPost(long sourceId, ParsedPost parsed) {
        Optional<Classification> classification = postClassifier.classify(
                sourceId, parsed.sourceCategoryExternalId(), parsed.sourceCategoryName());
        return classification.map(c -> new NewPost(sourceId, parsed.externalId(), truncate(parsed.title()),
                parsed.price(), parsed.url(), c.sourceCategoryId(), c.categoryId(), c.classifiedBy(),
                parsed.postedAt()));
    }

    private BackoffPolicy backoffPolicy() {
        return new BackoffPolicy(
                settingService.getInt(SettingKey.POLLING_BACKOFF_MULTIPLIER),
                settingService.getInt(SettingKey.POLLING_BACKOFF_MAX_INTERVAL_SECONDS),
                settingService.getInt(SettingKey.POLLING_TRANSIENT_FAILURE_THRESHOLD));
    }

    private static String truncate(String title) {
        return title.length() <= TITLE_MAX_LENGTH ? title : title.substring(0, TITLE_MAX_LENGTH);
    }
}
