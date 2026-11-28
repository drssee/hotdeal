package com.example.hotdeal.source.infrastructure.parser;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.example.hotdeal.source.domain.ParsedPost;
import com.example.hotdeal.support.Fixtures;

/** 루리웹 모바일 목록 파싱 (저장된 실제 응답 사용). */
class RuliwebHtmlParserTest {

    // 샘플을 받은 시각: 한국 시간 2026-11-28 20:30
    private static final Clock FETCHED_AT = Clock.fixed(Instant.parse("2026-11-28T11:30:00Z"), ZoneOffset.UTC);
    private static final int FIXTURE_POST_COUNT = 28;

    private final RuliwebHtmlParser parser = new RuliwebHtmlParser(FETCHED_AT);
    private final List<ParsedPost> posts = parser.parse(Fixtures.read("ruliweb-list.html"));

    @Test
    @DisplayName("공지·광고·BEST 행을 빼고 일반 글만 읽는다")
    void onlyNormalRows() {
        assertThat(posts).hasSize(FIXTURE_POST_COUNT);
        assertThat(posts).extracting(ParsedPost::externalId)
                .doesNotContain("38542")             // 운영 공지
                .doesNotHaveDuplicates();            // BEST는 일반 글의 중복 노출
        assertThat(posts.getFirst().externalId()).isEqualTo("109450");
        assertThat(posts.getLast().externalId()).isEqualTo("109420");
    }

    @Test
    @DisplayName("전체 제목·가격·카테고리 ID·작성 시각·PC 주소 링크를 뽑는다")
    void parsesFields() {
        ParsedPost first = posts.getFirst();

        assertThat(first.title()).isEqualTo("[롯데온] 다이제샌드 바닐라 5개+초코 5개+나샌드 5개 (14,110원/무료)");
        assertThat(first.price()).isEqualTo(14_110L);
        assertThat(first.sourceCategoryExternalId()).isEqualTo("12");
        assertThat(first.sourceCategoryName()).isEqualTo("음식");
        assertThat(first.postedAt()).isEqualTo(Instant.parse("2026-11-28T09:47:00Z"));
        assertThat(first.url()).isEqualTo("https://bbs.ruliweb.com/market/board/1020/read/109450");
    }

    @Test
    @DisplayName("PC 목록에서 잘리던 제목도 끝까지 나온다")
    void titlesAreNotTruncated() {
        assertThat(posts).extracting(ParsedPost::title).noneMatch(title -> title.endsWith("..."));
    }

    @Test
    @DisplayName("날짜만 표시된 지난 글은 작성 시각이 null이다 (#14)")
    void dateOnlyRowsHaveNoPostedAt() {
        assertThat(posts.getLast().postedAt()).isNull();
    }

    @Test
    @DisplayName("n페이지 주소는 page=n (#10)")
    void pageUrl() {
        assertThat(parser.pageUrl("https://m.ruliweb.com/market/board/1020", 2))
                .hasValue("https://m.ruliweb.com/market/board/1020?page=2");
    }

    @Test
    @DisplayName("글 행이 없는 응답은 SourceParseException")
    void noRows() {
        assertThatThrownBy(() -> parser.parse("<html><body>점검 중</body></html>"))
                .isInstanceOf(SourceParseException.class);
    }
}
