package com.example.hotdeal.setting.domain;

import java.util.Arrays;
import java.util.Optional;

/**
 * 전체 공통 운영 값 (#11). 여기에는 기본값만 두고, 실제 값은 settings 테이블이 우선한다.
 */
public enum SettingKey {

    // #10 이 시간보다 오래된 글은 저장만 하고 알림 제외
    NOTIFICATION_STALE_POST_MINUTES("notification.stale-post-minutes", "30"),

    // #15 발송 재시도
    NOTIFICATION_RETRY_MAX_ATTEMPTS("notification.retry.max-attempts", "5"),
    NOTIFICATION_RETRY_INITIAL_BACKOFF_SECONDS("notification.retry.initial-backoff-seconds", "60"),
    NOTIFICATION_RETRY_BACKOFF_MULTIPLIER("notification.retry.backoff-multiplier", "2"),

    // #9 폴링 백오프
    POLLING_BACKOFF_MULTIPLIER("polling.backoff.multiplier", "2"),
    POLLING_BACKOFF_MAX_INTERVAL_SECONDS("polling.backoff.max-interval-seconds", "1800"),
    POLLING_TRANSIENT_FAILURE_THRESHOLD("polling.transient-failure-threshold", "3"),

    // 소스 요청 1회 제한 시간. 느린 사이트가 폴링을 붙잡지 않도록
    POLLING_HTTP_TIMEOUT_SECONDS("polling.http-timeout-seconds", "10"),
    // 폴링 중 서버가 죽어도 락이 영원히 남지 않도록 하는 최대 보유 시간. 요청 제한 시간 × 페이지 수보다 길어야 한다
    POLLING_LOCK_AT_MOST_SECONDS("polling.lock-at-most-seconds", "300"),
    // #10 누락 복구로 다음 페이지를 연달아 읽을 때 페이지 사이 대기. 몰아서 요청하면 차단 위험
    POLLING_RECOVERY_PAGE_DELAY_MILLIS("polling.recovery.page-delay-millis", "1000"),

    // #16 요금제 정책
    PLAN_FREE_NOTIFICATION_DELAY_SECONDS("plan.free.notification-delay-seconds", "300"),
    PLAN_FREE_MAX_SUBSCRIPTIONS("plan.free.max-subscriptions", "1"),
    PLAN_PRO_NOTIFICATION_DELAY_SECONDS("plan.pro.notification-delay-seconds", "0"),
    PLAN_PRO_MAX_SUBSCRIPTIONS("plan.pro.max-subscriptions", "3");

    private final String key;
    private final String defaultValue;

    SettingKey(String key, String defaultValue) {
        this.key = key;
        this.defaultValue = defaultValue;
    }

    public String key() {
        return key;
    }

    public String defaultValue() {
        return defaultValue;
    }

    public static Optional<SettingKey> fromKey(String key) {
        return Arrays.stream(values()).filter(k -> k.key.equals(key)).findFirst();
    }
}
