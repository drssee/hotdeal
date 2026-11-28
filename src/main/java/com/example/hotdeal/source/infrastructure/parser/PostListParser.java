package com.example.hotdeal.source.infrastructure.parser;

import java.util.List;

import com.example.hotdeal.source.domain.ParsedPost;

/** 소스 응답 본문 → 글 목록. HTTP 요청은 하지 않는다 (요청은 폴링 단계 담당). */
public interface PostListParser {

    /** {@code sources.code} 값. */
    String sourceCode();

    /** @throws SourceParseException 응답 형식이 예상과 달라 읽을 수 없을 때 */
    List<ParsedPost> parse(String body);
}
