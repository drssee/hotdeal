package com.example.hotdeal.subscription.application;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.hotdeal.subscription.domain.MatchablePost;
import com.example.hotdeal.subscription.domain.Subscription;
import com.example.hotdeal.subscription.infrastructure.SubscriptionRepository;

/**
 * 새 글 → 알림 받을 사용자 (#3 선형 검사).
 * 폴링 1회분 새 글(보통 0~수 건)에 대해 켜진 구독을 한 번만 읽어 전부 검사한다.
 * 하루 수백 건 × 구독 1만 건 규모에서는 역색인 없이 충분하다 (역색인은 보류).
 */
@Service
public class SubscriptionMatcher {

    private final SubscriptionRepository subscriptionRepository;

    public SubscriptionMatcher(SubscriptionRepository subscriptionRepository) {
        this.subscriptionRepository = subscriptionRepository;
    }

    /**
     * 글마다 맞는 구독을 찾는다.
     * <pre>
     * 1. 켜진 구독을 한 번만 읽는다 (글마다 읽지 않음)
     * 2. 글마다 모든 구독에 조건 검사
     * 3. 한 사용자의 구독 여러 개가 맞아도 (글, 사용자)당 1건만: 알림은 한 번 (#6)
     * </pre>
     */
    @Transactional(readOnly = true)
    public List<Match> match(List<MatchablePost> posts) {
        if (posts.isEmpty()) {
            return List.of();
        }

        // 1. 구독 읽기 (id 순 → 같은 사용자의 구독이 여러 개 맞으면 먼저 만든 구독으로 기록)
        List<Subscription> subscriptions = subscriptionRepository.findByEnabledTrueOrderByIdAsc();

        List<Match> matches = new ArrayList<>();
        for (MatchablePost post : posts) {
            String normalizedTitle = post.normalizedTitle();
            Set<Long> matchedUsers = new HashSet<>();

            // 2. 조건 검사, 3. 사용자당 1건
            for (Subscription subscription : subscriptions) {
                if (!matchedUsers.contains(subscription.getUserId())
                        && subscription.matches(post, normalizedTitle)) {
                    matchedUsers.add(subscription.getUserId());
                    matches.add(new Match(post.postId(), subscription.getUserId(), subscription.getId()));
                }
            }
        }
        return matches;
    }

    /** 알림 대상 1건. 다음 단계에서 Outbox(post_id, user_id Unique)에 들어간다. */
    public record Match(long postId, long userId, long subscriptionId) {
    }
}
