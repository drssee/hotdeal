package com.example.hotdeal.source.domain;

import java.time.Instant;

/**
 * 폴링 백오프 (#9). 값은 settings에서 읽어 만든다 (#11).
 * <ul>
 *   <li>성공: 원래 주기로 복귀, 실패 횟수 초기화</li>
 *   <li>403·429: 간격 × 배수 (최대 간격까지)</li>
 *   <li>5xx·타임아웃: 연속 실패가 기준 횟수 이상이면 간격 × 배수, 그 전에는 같은 간격으로 재시도</li>
 * </ul>
 * 관리자가 기본 주기를 최대 간격보다 길게 잡았다면 기본 주기를 우선한다.
 */
public record BackoffPolicy(int multiplier, int maxIntervalSec, int transientFailureThreshold) {

    /** 성공: 원래 주기로 돌아가고 실패 횟수를 초기화한다. */
    public PollSchedule afterSuccess(int baseIntervalSec, Instant now) {
        return new PollSchedule(baseIntervalSec, 0, now.plusSeconds(baseIntervalSec));
    }

    /** 실패: 실패 종류와 연속 실패 횟수에 따라 간격을 늘리거나 유지한다. */
    public PollSchedule afterFailure(PollFailure failure, int baseIntervalSec, int currentIntervalSec,
                                     int consecutiveFailures, Instant now) {
        int failures = consecutiveFailures + 1;
        boolean shouldSlowDown = switch (failure) {
            case BLOCKED -> true;
            case TRANSIENT -> failures >= transientFailureThreshold;
        };
        int interval = Math.max(baseIntervalSec, currentIntervalSec);
        if (shouldSlowDown) {
            // 최대 간격까지만 늘린다. 단, 기본 주기가 최대 간격보다 길면 기본 주기를 쓴다
            long multiplied = (long) interval * multiplier;
            interval = (int) Math.max(baseIntervalSec, Math.min(multiplied, maxIntervalSec));
        }
        return new PollSchedule(interval, failures, now.plusSeconds(interval));
    }
}
