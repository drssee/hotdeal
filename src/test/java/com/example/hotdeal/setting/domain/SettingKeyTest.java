package com.example.hotdeal.setting.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.util.Arrays;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 설정 키: 중복 없음, 기본값 형식, 결정된 정책 값. */
class SettingKeyTest {

    @Test
    @DisplayName("설정 키는 중복되지 않는다")
    void keysAreUnique() {
        long distinct = Arrays.stream(SettingKey.values()).map(SettingKey::key).distinct().count();

        assertThat(distinct).isEqualTo(SettingKey.values().length);
    }

    @Test
    @DisplayName("모든 기본값은 정수로 읽을 수 있다")
    void defaultValuesAreIntegers() {
        for (SettingKey key : SettingKey.values()) {
            assertThatCode(() -> Integer.parseInt(key.defaultValue()))
                    .as(key.key())
                    .doesNotThrowAnyException();
        }
    }

    @Test
    @DisplayName("결정된 정책 기본값: 무료 5분 지연·구독 1개, 유료 즉시·구독 3개, 오래된 글 30분")
    void policyDefaults() {
        assertThat(SettingKey.PLAN_FREE_NOTIFICATION_DELAY_SECONDS.defaultValue()).isEqualTo("300");
        assertThat(SettingKey.PLAN_FREE_MAX_SUBSCRIPTIONS.defaultValue()).isEqualTo("1");
        assertThat(SettingKey.PLAN_PRO_NOTIFICATION_DELAY_SECONDS.defaultValue()).isEqualTo("0");
        assertThat(SettingKey.PLAN_PRO_MAX_SUBSCRIPTIONS.defaultValue()).isEqualTo("3");
        assertThat(SettingKey.NOTIFICATION_STALE_POST_MINUTES.defaultValue()).isEqualTo("30");
    }

    @Test
    @DisplayName("문자열 키로 SettingKey를 찾는다")
    void fromKey() {
        assertThat(SettingKey.fromKey("plan.free.max-subscriptions")).contains(SettingKey.PLAN_FREE_MAX_SUBSCRIPTIONS);
        assertThat(SettingKey.fromKey("unknown")).isEmpty();
    }
}
