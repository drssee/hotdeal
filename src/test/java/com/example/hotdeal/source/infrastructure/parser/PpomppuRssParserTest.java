package com.example.hotdeal.source.infrastructure.parser;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.example.hotdeal.source.domain.ParsedPost;
import com.example.hotdeal.support.Fixtures;

/** 뽐뿌 RSS 파싱 (저장된 실제 응답 사용). */
class PpomppuRssParserTest {

    private static final int FIXTURE_ITEM_COUNT = 15;

    private final PpomppuRssParser parser = new PpomppuRssParser();

    @Test
    @DisplayName("RSS의 글을 순서대로 모두 읽는다")
    void parsesAllItems() {
        // when
        List<ParsedPost> posts = parser.parse(Fixtures.read("ppomppu-rss.xml"));

        // then
        assertThat(posts).hasSize(FIXTURE_ITEM_COUNT);
        assertThat(posts).extracting(ParsedPost::externalId).startsWith("752546", "752545");
    }

    @Test
    @DisplayName("글번호·제목·가격·링크·작성 시각을 뽑고, 카테고리는 없다")
    void parsesFields() {
        // when
        ParsedPost first = parser.parse(Fixtures.read("ppomppu-rss.xml")).getFirst();

        // then
        assertThat(first.externalId()).isEqualTo("752546");
        assertThat(first.title()).isEqualTo("[롯데온] 살맛나네, 해남, 해창, 송명섭 막걸리 모음전 2탄(19,050원,무료)");
        assertThat(first.price()).isEqualTo(19_050L);
        assertThat(first.url()).isEqualTo("http://www.ppomppu.co.kr/zboard/view.php?id=ppomppu&no=752546");
        assertThat(first.postedAt()).isEqualTo(Instant.parse("2026-11-28T11:14:55Z"));
        assertThat(first.sourceCategoryExternalId()).isNull();
        assertThat(first.sourceCategoryName()).isNull();
    }

    @Test
    @DisplayName("샘플의 모든 글에서 가격을 뽑는다")
    void allFixturePricesExtracted() {
        // when
        List<ParsedPost> posts = parser.parse(Fixtures.read("ppomppu-rss.xml"));

        // then
        assertThat(posts).extracting(ParsedPost::price).doesNotContainNull();
    }

    @Test
    @DisplayName("RSS는 다음 페이지가 없어 복구용 페이지 주소가 없다 (#10)")
    void noPageUrl() {
        assertThat(parser.pageUrl("https://www.ppomppu.co.kr/rss.php?id=ppomppu", 2)).isEmpty();
    }

    @Test
    @DisplayName("RSS가 아닌 응답(차단 페이지 등)은 SourceParseException")
    void invalidBody() {
        assertThatThrownBy(() -> parser.parse("<html><body>Access Denied</body></html>"))
                .isInstanceOf(SourceParseException.class);
    }
}
