package com.example.hotdeal.source.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 폴링 백오프 간격 계산. */
class BackoffPolicyTest {

    private static final Instant NOW = Instant.parse("2026-11-28T10:00:00Z");
    private static final int BASE = 60;

    // 기본값: 배수 2, 최대 30분, 일시 실패 3회부터 간격 증가
    private final BackoffPolicy policy = new BackoffPolicy(2, 1800, 3);

    @Test
    @DisplayName("성공하면 원래 주기로 돌아가고 실패 횟수가 0이 된다")
    void successResets() {
        PollSchedule schedule = policy.afterSuccess(BASE, NOW);

        assertThat(schedule).isEqualTo(new PollSchedule(BASE, 0, NOW.plusSeconds(BASE)));
    }

    @Test
    @DisplayName("403·429는 바로 간격을 2배로 늘린다")
    void blockedDoubles() {
        PollSchedule schedule = policy.afterFailure(PollFailure.BLOCKED, BASE, BASE, 0, NOW);

        assertThat(schedule).isEqualTo(new PollSchedule(120, 1, NOW.plusSeconds(120)));
    }

    @Test
    @DisplayName("차단이 이어지면 간격이 계속 2배가 되지만 최대 30분을 넘지 않는다")
    void blockedCapped() {
        PollSchedule schedule = policy.afterFailure(PollFailure.BLOCKED, BASE, 1200, 5, NOW);

        assertThat(schedule.currentIntervalSec()).isEqualTo(1800);
        assertThat(schedule.nextPollAt()).isEqualTo(NOW.plusSeconds(1800));
    }

    @Test
    @DisplayName("일시 실패는 기준 횟수 전까지 같은 간격으로 재시도한다")
    void transientBelowThreshold() {
        PollSchedule first = policy.afterFailure(PollFailure.TRANSIENT, BASE, BASE, 0, NOW);
        PollSchedule second = policy.afterFailure(PollFailure.TRANSIENT, BASE, BASE, 1, NOW);

        assertThat(first).isEqualTo(new PollSchedule(BASE, 1, NOW.plusSeconds(BASE)));
        assertThat(second).isEqualTo(new PollSchedule(BASE, 2, NOW.plusSeconds(BASE)));
    }

    @Test
    @DisplayName("일시 실패가 연속 3회째가 되면 간격을 늘린다")
    void transientAtThreshold() {
        PollSchedule schedule = policy.afterFailure(PollFailure.TRANSIENT, BASE, BASE, 2, NOW);

        assertThat(schedule).isEqualTo(new PollSchedule(120, 3, NOW.plusSeconds(120)));
    }

    @Test
    @DisplayName("차단으로 늘어난 간격은 일시 실패(기준 전)에서도 줄어들지 않는다")
    void transientKeepsIncreasedInterval() {
        PollSchedule schedule = policy.afterFailure(PollFailure.TRANSIENT, BASE, 480, 0, NOW);

        assertThat(schedule.currentIntervalSec()).isEqualTo(480);
    }

    @Test
    @DisplayName("관리자가 기본 주기를 최대 간격보다 길게 잡으면 기본 주기를 지킨다")
    void baseLongerThanMax() {
        PollSchedule schedule = policy.afterFailure(PollFailure.BLOCKED, 3600, 3600, 0, NOW);

        assertThat(schedule.currentIntervalSec()).isEqualTo(3600);
    }

    @Test
    @DisplayName("관리자가 기본 주기를 늘린 직후 실패해도 새 기본 주기보다 짧아지지 않는다")
    void baseIncreasedByAdmin() {
        PollSchedule schedule = policy.afterFailure(PollFailure.TRANSIENT, 300, 60, 0, NOW);

        assertThat(schedule.currentIntervalSec()).isEqualTo(300);
    }
}
