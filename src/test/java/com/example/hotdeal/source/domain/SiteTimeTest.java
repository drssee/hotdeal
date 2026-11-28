package com.example.hotdeal.source.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** 사이트 표기 시각 → Instant 변환. */
class SiteTimeTest {

    // 한국 시간 2026-11-28 20:30
    private static final Clock NOW = Clock.fixed(Instant.parse("2026-11-28T11:30:00Z"), ZoneOffset.UTC);

    @Test
    @DisplayName("\"18:47\"은 한국 시간 오늘 18:47이다")
    void hourMinuteToday() {
        assertThat(SiteTime.fromHourMinute(" 18:47 ", NOW)).isEqualTo(Instant.parse("2026-11-28T09:47:00Z"));
    }

    @Test
    @DisplayName("자정 직후 폴링에서 지금보다 늦은 시각(23:58)은 어제 글이다")
    void hourMinuteAfterNowIsYesterday() {
        // given: 한국 시간 2026-11-29 00:03
        Clock afterMidnight = Clock.fixed(Instant.parse("2026-11-28T15:03:00Z"), ZoneOffset.UTC);

        // when / then
        assertThat(SiteTime.fromHourMinute("23:58", afterMidnight)).isEqualTo(Instant.parse("2026-11-28T14:58:00Z"));
    }

    @ParameterizedTest(name = "{0}")
    @DisplayName("분 단위가 아닌 날짜 표기는 null (#14)")
    @ValueSource(strings = {"2026.11.27", "11-18", "11.27", ""})
    void dateOnlyIsNull(String text) {
        assertThat(SiteTime.fromHourMinute(text, NOW)).isNull();
    }

    @Test
    @DisplayName("\"2026-11-28 19:49:49\"는 한국 시간으로 읽는다")
    void fullTimestamp() {
        assertThat(SiteTime.fromFull("2026-11-28 19:49:49")).isEqualTo(Instant.parse("2026-11-28T10:49:49Z"));
    }

    @Test
    @DisplayName("형식이 다른 전체 시각은 null")
    void invalidFullTimestamp() {
        assertThat(SiteTime.fromFull("11-18")).isNull();
    }
}
