package com.example.hotdeal.source.application;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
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

    /** 실패만 기록한다. 저장할 글 없이 {@link #record}를 실행해 다음 일정에 백오프만 반영된다. */
    @Transactional
    public void recordFailure(long sourceId, PollFailure failure) {
        record(sourceId, List.of(), failure);
    }

    /**
     * 폴링 결과를 DB에 반영한다. 아래 세 단계가 한 트랜잭션이라 전부 반영되거나 전부 취소된다.
     * <pre>
     * 1. 분류       파싱된 글마다 소스 카테고리 → 우리 카테고리. 공지 등 수집 제외는 버림
     * 2. 새 글 저장  처음 본 글만 저장되고 돌려받음 (이미 본 글은 조용히 건너뜀)
     * 3. 다음 일정   성공 → 원래 주기, 실패 → 백오프 (sources.next_poll_at 등 갱신)
     * </pre>
     * 하나만 반영되면 안 되는 이유: 저장만 되고 일정이 안 바뀌면 5초 뒤 바로 또 요청하고,
     * 일정만 성공으로 바뀌고 저장이 실패하면 실패가 백오프에 반영되지 않는다.
     *
     * @param failure 성공이면 null. 누락 복구 중 다음 페이지에서 막혔다면 그 실패:
     *                이미 받은 페이지의 글은 살리고, 차단 신호는 백오프에 반영한다
     * @return 이번에 처음 저장된 글 (다음 단계인 알림 매칭의 대상)
     */
    @Transactional
    public List<SavedPost> record(long sourceId, List<ParsedPost> parsedPosts, PollFailure failure) {
        Source source = sourceRepository.findById(sourceId).orElseThrow();

        // 1. 분류 후 저장할 글로 변환. 수집 제외 카테고리(공지 등) 글은 버린다
        List<NewPost> posts = new ArrayList<>();
        for (ParsedPost parsed : parsedPosts) {
            Optional<Classification> classification = postClassifier.classify(
                    sourceId, parsed.sourceCategoryExternalId(), parsed.sourceCategoryName());
            if (classification.isEmpty()) {
                continue;
            }
            Classification c = classification.get();
            String title = parsed.title().substring(0, Math.min(parsed.title().length(), TITLE_MAX_LENGTH));
            posts.add(new NewPost(sourceId, parsed.externalId(), title, parsed.price(), parsed.url(),
                    c.sourceCategoryId(), c.categoryId(), c.classifiedBy(), parsed.postedAt()));
        }
        // 2. 새 글 저장. 이미 본 글은 DB Unique(source_id, external_id)에 걸려 저장되지 않는다
        List<SavedPost> saved = postService.saveNewPosts(posts);

        // 3. 다음 일정. 백오프 값은 매번 settings에서 읽어 재시작 없이 반영한다
        //    source는 JPA 엔티티라 값만 바꾸면 트랜잭션 커밋 때 UPDATE된다
        Instant now = clock.instant();
        BackoffPolicy policy = new BackoffPolicy(
                settingService.getInt(SettingKey.POLLING_BACKOFF_MULTIPLIER),
                settingService.getInt(SettingKey.POLLING_BACKOFF_MAX_INTERVAL_SECONDS),
                settingService.getInt(SettingKey.POLLING_TRANSIENT_FAILURE_THRESHOLD));
        source.applySchedule(failure == null
                ? policy.afterSuccess(source.getBaseIntervalSec(), now)
                : policy.afterFailure(failure, source.getBaseIntervalSec(), source.getCurrentIntervalSec(),
                        source.getConsecutiveFailures(), now));
        return saved;
    }
}
