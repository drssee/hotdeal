package com.example.hotdeal.subscription.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;

import com.example.hotdeal.subscription.application.SubscriptionMatcher.Match;
import com.example.hotdeal.subscription.domain.MatchMode;
import com.example.hotdeal.subscription.domain.MatchablePost;
import com.example.hotdeal.subscription.domain.Subscription;
import com.example.hotdeal.subscription.infrastructure.SubscriptionRepository;
import com.example.hotdeal.support.IntegrationTest;

/** DB의 구독으로 새 글의 알림 대상을 찾는다. */
@IntegrationTest
class SubscriptionMatcherTest {

    private static final long DIGITAL = 2L;

    @Autowired
    SubscriptionMatcher matcher;

    @Autowired
    SubscriptionRepository subscriptionRepository;

    @Autowired
    JdbcClient jdbcClient;

    @Test
    @DisplayName("글마다 조건이 맞는 구독의 사용자를 찾는다")
    void findsMatchingUsers() {
        // given
        long alice = user("alice@example.com");
        long bob = user("bob@example.com");
        Subscription airpods = subscribe(alice, "에어팟");
        subscribe(bob, "갤럭시");
        MatchablePost post = new MatchablePost(100L, "[쿠팡] 에어팟 프로2", 199_000L, DIGITAL);

        // when
        List<Match> matches = matcher.match(List.of(post));

        // then
        assertThat(matches).containsExactly(new Match(100L, alice, airpods.getId()));
    }

    @Test
    @DisplayName("한 사용자의 구독 여러 개가 같은 글에 맞아도 알림 대상은 1건이고, 먼저 만든 구독으로 기록한다 (#6)")
    void oneMatchPerUser() {
        // given
        long alice = user("alice@example.com");
        Subscription first = subscribe(alice, "에어팟");
        subscribe(alice, "프로2");

        // when
        List<Match> matches = matcher.match(List.of(new MatchablePost(100L, "에어팟 프로2", null, DIGITAL)));

        // then
        assertThat(matches).containsExactly(new Match(100L, alice, first.getId()));
    }

    @Test
    @DisplayName("꺼진 구독은 검사하지 않는다")
    void disabledSubscription() {
        // given
        long alice = user("alice@example.com");
        Subscription subscription = subscribe(alice, "에어팟");
        jdbcClient.sql("UPDATE subscriptions SET enabled = FALSE WHERE id = ?").param(subscription.getId()).update();

        // when
        List<Match> matches = matcher.match(List.of(new MatchablePost(100L, "에어팟", null, DIGITAL)));

        // then
        assertThat(matches).isEmpty();
    }

    @Test
    @DisplayName("여러 글을 한 번에 검사한다 (폴링 1회분)")
    void multiplePosts() {
        // given
        long alice = user("alice@example.com");
        long bob = user("bob@example.com");
        Subscription airpods = subscribe(alice, "에어팟");
        Subscription galaxy = subscribe(bob, "갤럭시");

        // when
        List<Match> matches = matcher.match(List.of(
                new MatchablePost(100L, "에어팟 프로2", null, DIGITAL),
                new MatchablePost(101L, "갤럭시 S26", null, DIGITAL),
                new MatchablePost(102L, "소니 헤드폰", null, DIGITAL)));

        // then
        assertThat(matches).containsExactly(
                new Match(100L, alice, airpods.getId()),
                new Match(101L, bob, galaxy.getId()));
    }

    private long user(String email) {
        GeneratedKeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcClient.sql("""
                        INSERT INTO users (email, password_hash, plan, created_at)
                        VALUES (?, 'hash', 'FREE', UTC_TIMESTAMP(6))
                        """)
                .param(email)
                .update(keyHolder);
        return keyHolder.getKey().longValue();
    }

    private Subscription subscribe(long userId, String includeKeywords) {
        return subscriptionRepository.save(
                new Subscription(userId, null, includeKeywords, MatchMode.ALL, "", null));
    }
}
