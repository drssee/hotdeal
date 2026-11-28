package com.example.hotdeal.source.domain;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 핫딜 제목 끝 괄호에서 가격을 뽑는다. 예: {@code (19,050원/무료)}, {@code (티멤 13,460원/무료)}.
 * 괄호 안 첫 금액이 상품가, 그 뒤는 배송비라 첫 금액만 쓴다.
 * 확실하지 않으면 null → 가격 조건이 있는 구독에는 보내지 않는다 (#3).
 */
public final class PriceExtractor {

    private static final Pattern TRAILING_PARENTHESES = Pattern.compile("\\(([^()]*)\\)\\s*$");

    // "1.5만원"처럼 단위가 붙은 금액은 잘못 읽을 위험이 있어 숫자 바로 뒤에 "원"이 오는 경우만 인정한다
    private static final Pattern WON_AMOUNT = Pattern.compile("(?<![\\d.,])(\\d{1,3}(?:,\\d{3})+|\\d+)원");

    private PriceExtractor() {
    }

    public static Long extract(String title) {
        Matcher parentheses = TRAILING_PARENTHESES.matcher(title);
        if (!parentheses.find()) {
            return null;
        }
        Matcher amount = WON_AMOUNT.matcher(parentheses.group(1));
        if (!amount.find()) {
            return null;
        }
        return Long.parseLong(amount.group(1).replace(",", ""));
    }
}
