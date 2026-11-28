package com.example.hotdeal.source.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.DisplayName;

/** 제목에서 가격 추출. */
class PriceExtractorTest {

    @ParameterizedTest(name = "{0} → {1}")
    @DisplayName("제목 끝 괄호의 첫 금액을 가격으로 뽑는다")
    @CsvSource(delimiter = '|', value = {
            "[네이버] 경북 부사사과 특품 3kg (12,900원/무료)               | 12900",
            "[롯데온] 막걸리 모음전 2탄(19,050원,무료)                     | 19050",
            "[11번가] 오리온 통크 초코, 45g, 20개 (티멤 13,460원/무료)      | 13460",
            "[롯데온] 크리켓 아동 상하 세트 (6,230원/2,500원)              | 6230",
            "[네이버] LG 그램 프로 RTX5050 (3,399,000원/무료)             | 3399000",
            "[쿠팡] 쉼표 없는 가격 (9900원/무료)                          | 9900",
    })
    void extractsFirstAmount(String title, long expected) {
        assertThat(PriceExtractor.extract(title)).isEqualTo(expected);
    }

    @ParameterizedTest(name = "{0}")
    @DisplayName("확실하지 않으면 null (가격 조건 구독에 보내지 않음, #3)")
    @ValueSource(strings = {
            "[이벤트] 가격 표기 없는 글",
            "[쿠팡] 괄호 안에 금액 없음 (무료배송)",
            "[쿠팡] 만원 단위 표기 (1.5만원/무료)",
            "[쿠팡] 괄호가 끝에 있지 않음 (12,900원) 한정수량",
    })
    void nullWhenUncertain(String title) {
        assertThat(PriceExtractor.extract(title)).isNull();
    }
}
