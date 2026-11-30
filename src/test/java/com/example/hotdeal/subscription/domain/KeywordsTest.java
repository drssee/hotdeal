package com.example.hotdeal.subscription.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 구독 키워드 파싱·정규화. */
class KeywordsTest {

    @Test
    @DisplayName("쉼표로 나누고 공백을 모두 빼고 소문자로 바꾼다")
    void parse() {
        assertThat(Keywords.parse(" 에어팟 프로2 , RTX 5080")).containsExactly("에어팟프로2", "rtx5080");
    }

    @Test
    @DisplayName("빈 문자열·빈 항목은 키워드가 아니다")
    void emptyItems() {
        assertThat(Keywords.parse("")).isEmpty();
        assertThat(Keywords.parse("  ")).isEmpty();
        assertThat(Keywords.parse("에어팟, ,")).containsExactly("에어팟");
    }
}
