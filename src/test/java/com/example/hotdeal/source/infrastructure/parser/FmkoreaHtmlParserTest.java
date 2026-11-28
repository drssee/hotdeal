package com.example.hotdeal.source.infrastructure.parser;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.example.hotdeal.source.domain.ParsedPost;
import com.example.hotdeal.support.Fixtures;

/** 펨코 목록 파싱 (저장된 실제 응답 사용). */
class FmkoreaHtmlParserTest {

    // 샘플을 받은 시각: 한국 시간 2026-11-28 20:30
    private static final Clock FETCHED_AT = Clock.fixed(Instant.parse("2026-11-28T11:30:00Z"), ZoneOffset.UTC);
    private static final int FIXTURE_POST_COUNT = 20;

    private final FmkoreaHtmlParser parser = new FmkoreaHtmlParser(FETCHED_AT);
    private final List<ParsedPost> posts = parser.parse(Fixtures.read("fmkorea-list.html"));

    @Test
    @DisplayName("핫딜 글 목록을 읽고, 상단 공지·인기글 표는 읽지 않는다")
    void parsesWidgetOnly() {
        assertThat(posts).hasSize(FIXTURE_POST_COUNT);
        assertThat(posts).extracting(ParsedPost::externalId)
                .doesNotContain("10603297958")   // 상단 인기글
                .doesNotHaveDuplicates();
    }

    @Test
    @DisplayName("제목은 [쇼핑몰] 상품명, 가격은 가격 칸에서, 카테고리 ID·작성 시각·링크를 뽑는다")
    void parsesFields() {
        ParsedPost first = posts.getFirst();

        assertThat(first.externalId()).isEqualTo("10604652759");
        assertThat(first.title()).isEqualTo("[알리] 7hz 제로3 이어폰");
        assertThat(first.price()).isEqualTo(30_700L);
        assertThat(first.sourceCategoryExternalId()).isEqualTo("1254381811");
        assertThat(first.sourceCategoryName()).isEqualTo("PC제품");
        assertThat(first.postedAt()).isEqualTo(Instant.parse("2026-11-28T11:02:00Z"));
        assertThat(first.url()).isEqualTo("https://www.fmkorea.com/10604652759");
    }

    @Test
    @DisplayName("가격 칸이 '무료'면 0원이다")
    void freeIsZero() {
        ParsedPost free = posts.stream().filter(p -> p.externalId().equals("10604208456")).findFirst().orElseThrow();

        assertThat(free.price()).isZero();
    }

    @ParameterizedTest(name = "{0} → {1}")
    @DisplayName("가격 칸 원화 표기를 읽는다")
    @CsvSource(delimiter = '|', value = {"30,700원 | 30700", "111,710원 | 111710", "900원 | 900", "무료 | 0"})
    void parsePrice(String text, long expected) {
        assertThat(FmkoreaHtmlParser.parsePrice(text)).isEqualTo(expected);
    }

    @ParameterizedTest(name = "{0}")
    @DisplayName("원화가 아니거나 애매한 가격 칸은 null")
    @ValueSource(strings = {"다양", "$349", "1.5만원", ""})
    void uncertainPriceIsNull(String text) {
        assertThat(FmkoreaHtmlParser.parsePrice(text)).isNull();
    }

    @Test
    @DisplayName("n페이지 주소는 page=n (#10)")
    void pageUrl() {
        assertThat(parser.pageUrl("https://www.fmkorea.com/hotdeal", 3)).hasValue("https://www.fmkorea.com/hotdeal?page=3");
    }

    @Test
    @DisplayName("글이 없는 응답(차단 페이지 등)은 SourceParseException")
    void blockedPage() {
        assertThatThrownBy(() -> parser.parse("<html><body>잠시 후 다시 시도해주세요</body></html>"))
                .isInstanceOf(SourceParseException.class);
    }
}
