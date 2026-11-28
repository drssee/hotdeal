package com.example.hotdeal.setting.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.example.hotdeal.setting.domain.SettingKey;
import com.example.hotdeal.setting.infrastructure.SettingRepository;
import com.example.hotdeal.support.IntegrationTest;

/** 설정 값 조회(DB 우선, 없으면 기본값)와 변경. */
@IntegrationTest
class SettingServiceTest {

    @Autowired
    SettingService settingService;

    @Autowired
    SettingRepository settingRepository;

    @Test
    @DisplayName("DB에 값이 없으면 코드 기본값을 쓴다")
    void defaultWhenMissing() {
        assertThat(settingService.getInt(SettingKey.NOTIFICATION_STALE_POST_MINUTES)).isEqualTo(30);
    }

    @Test
    @DisplayName("관리자가 저장한 값이 기본값보다 우선한다")
    void storedValueOverridesDefault() {
        settingService.set(SettingKey.NOTIFICATION_STALE_POST_MINUTES, "45");

        assertThat(settingService.getInt(SettingKey.NOTIFICATION_STALE_POST_MINUTES)).isEqualTo(45);
    }

    @Test
    @DisplayName("같은 키를 다시 저장하면 새 행을 만들지 않고 값을 바꾼다")
    void updateExisting() {
        settingService.set(SettingKey.PLAN_FREE_MAX_SUBSCRIPTIONS, "2");
        settingService.set(SettingKey.PLAN_FREE_MAX_SUBSCRIPTIONS, "4");

        assertThat(settingService.getInt(SettingKey.PLAN_FREE_MAX_SUBSCRIPTIONS)).isEqualTo(4);
        assertThat(settingRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("정수가 아닌 값은 저장을 거부하고 DB에 남기지 않는다")
    void rejectInvalidValue() {
        assertThatThrownBy(() -> settingService.set(SettingKey.POLLING_BACKOFF_MULTIPLIER, "two"))
                .isInstanceOf(InvalidSettingValueException.class);

        assertThat(settingRepository.findById(SettingKey.POLLING_BACKOFF_MULTIPLIER.key())).isEmpty();
    }
}
