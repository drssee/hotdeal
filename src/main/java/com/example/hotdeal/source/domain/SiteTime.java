package com.example.hotdeal.source.domain;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.regex.Pattern;

/** 소스 사이트(한국 시간) 목록의 작성 시각 표기를 Instant로 바꾼다. */
public final class SiteTime {

    /** 소스 사이트가 모두 한국 사이트라 표기 시각은 KST. 운영 값이 아니라 사이트 고정 사실. */
    public static final ZoneId SITE_ZONE = ZoneId.of("Asia/Seoul");

    private static final Pattern HOUR_MINUTE = Pattern.compile("\\d{1,2}:\\d{2}");
    private static final DateTimeFormatter HOUR_MINUTE_FORMAT = DateTimeFormatter.ofPattern("H:mm");
    private static final DateTimeFormatter FULL_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private SiteTime() {
    }

    /**
     * 오늘 글에만 붙는 "14:32" 표기. 날짜가 없으므로 지금보다 미래가 되면 어제 글로 본다(자정 직후 폴링).
     * "11.27"처럼 분 단위가 아닌 표기는 null (#14).
     */
    public static Instant fromHourMinute(String text, Clock clock) {
        String value = text.strip();
        if (!HOUR_MINUTE.matcher(value).matches()) {
            return null;
        }
        LocalTime time = LocalTime.parse(value, HOUR_MINUTE_FORMAT);
        ZonedDateTime now = ZonedDateTime.now(clock.withZone(SITE_ZONE));
        ZonedDateTime posted = now.toLocalDate().atTime(time).atZone(SITE_ZONE);
        if (posted.isAfter(now)) {
            posted = posted.minusDays(1);
        }
        return posted.toInstant();
    }

    /** "2026-11-28 19:49:49" 표기. 형식이 다르면 null. */
    public static Instant fromFull(String text) {
        try {
            return LocalDateTime.parse(text.strip(), FULL_FORMAT).atZone(SITE_ZONE).toInstant();
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
