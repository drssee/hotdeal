package com.example.hotdeal.subscription.domain;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 구독 키워드 처리. 저장 형식은 쉼표 구분 문자열 ("에어팟, 프로2").
 * 핫딜 제목은 띄어쓰기가 제각각이라(`에어팟프로2` / `에어팟 프로 2`) 공백을 모두 빼고 비교한다 (#3).
 */
public final class Keywords {

    private static final String SEPARATOR = ",";
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private Keywords() {
    }

    /** 쉼표로 나누고 정규화한다. 빈 항목은 버린다. */
    public static List<String> parse(String stored) {
        if (stored == null || stored.isBlank()) {
            return List.of();
        }
        return Arrays.stream(stored.split(SEPARATOR))
                .map(Keywords::normalize)
                .filter(keyword -> !keyword.isEmpty())
                .toList();
    }

    /** 공백 제거 + 소문자 (영문 모델명 대소문자 차이 무시: RTX = rtx). */
    public static String normalize(String text) {
        return WHITESPACE.matcher(text).replaceAll("").toLowerCase(Locale.ROOT);
    }
}
