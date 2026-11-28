package com.example.hotdeal.source.infrastructure.parser;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.example.hotdeal.source.domain.ParsedPost;
import com.example.hotdeal.support.Fixtures;

/** 클리앙 목록 파싱 (저장된 실제 응답 사용). */
class ClienHtmlParserTest {

    private static final int FIXTURE_POST_COUNT = 30;
    private static final String NOTICE_POST_NO = "19294482";

    private final ClienHtmlParser parser = new ClienHtmlParser();
    private final List<ParsedPost> posts = parser.parse(Fixtures.read("clien-list.html"));

    @Test
    @DisplayName("상단 고정 공지는 중복으로 읽지 않고, 일반 목록의 원래 자리에서 한 번만 읽는다")
    void pinnedNoticeReadOnce() {
        assertThat(posts).hasSize(FIXTURE_POST_COUNT);
        assertThat(posts).extracting(ParsedPost::externalId).doesNotHaveDuplicates().containsOnlyOnce(NOTICE_POST_NO);
        assertThat(posts.getFirst().externalId()).isNotEqualTo(NOTICE_POST_NO);
    }

    @Test
    @DisplayName("글번호·전체 제목·카테고리 ID·초 단위 작성 시각·링크를 뽑는다")
    void parsesFields() {
        ParsedPost first = posts.getFirst();

        assertThat(first.externalId()).isEqualTo("19299738");
        assertThat(first.title()).isEqualTo("미마존 에어팟프로 3 149 usd");
        assertThat(first.sourceCategoryExternalId()).isEqualTo("1000236");
        assertThat(first.sourceCategoryName()).isEqualTo("상품정보");
        assertThat(first.postedAt()).isEqualTo(Instant.parse("2026-11-28T10:49:49Z"));
        assertThat(first.url()).isEqualTo("https://www.clien.net/service/board/jirum/19299738");
    }

    @Test
    @DisplayName("원화 표기가 없는 제목(달러 등)은 가격이 null이다")
    void foreignPriceIsNull() {
        ParsedPost dollar = posts.stream().filter(p -> p.externalId().equals("19299570")).findFirst().orElseThrow();

        assertThat(dollar.title()).contains("$349.20");
        assertThat(dollar.price()).isNull();
    }

    @Test
    @DisplayName("모든 글에 작성 시각이 있다")
    void allPostedAtPresent() {
        assertThat(posts).extracting(ParsedPost::postedAt).doesNotContainNull();
    }

    @Test
    @DisplayName("클리앙은 페이지를 0부터 세므로 2페이지는 po=1 (#10)")
    void pageUrl() {
        assertThat(parser.pageUrl("https://www.clien.net/service/board/jirum", 2))
                .hasValue("https://www.clien.net/service/board/jirum?po=1");
    }

    @Test
    @DisplayName("글 행이 없는 응답은 SourceParseException")
    void noRows() {
        assertThatThrownBy(() -> parser.parse("<html><body></body></html>"))
                .isInstanceOf(SourceParseException.class);
    }
}
