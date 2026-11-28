package com.example.hotdeal.post.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 제목 + 가격 해시. */
class ContentHashTest {

    @Test
    @DisplayName("제목과 가격이 같으면 해시가 같고, 64자 hex다")
    void sameInputSameHash() {
        String first = ContentHash.of("에어팟 프로2", 199_000L);
        String second = ContentHash.of("에어팟 프로2", 199_000L);

        assertThat(first).isEqualTo(second).hasSize(64).matches("[0-9a-f]{64}");
    }

    @Test
    @DisplayName("제목이 [품절]로 바뀌거나 가격이 바뀌면 해시가 달라진다")
    void changedTitleOrPrice() {
        String original = ContentHash.of("에어팟 프로2", 199_000L);

        assertThat(ContentHash.of("[품절] 에어팟 프로2", 199_000L)).isNotEqualTo(original);
        assertThat(ContentHash.of("에어팟 프로2", 189_000L)).isNotEqualTo(original);
    }

    @Test
    @DisplayName("가격 없음과 0원은 다르게 본다")
    void nullPriceDiffersFromZero() {
        assertThat(ContentHash.of("무료 쿠폰", null)).isNotEqualTo(ContentHash.of("무료 쿠폰", 0L));
    }

    @Test
    @DisplayName("제목 끝 숫자와 가격 앞자리가 이어 붙어 같은 입력이 되지 않는다")
    void separatorPreventsCollision() {
        assertThat(ContentHash.of("A1", 23L)).isNotEqualTo(ContentHash.of("A12", 3L));
    }
}
