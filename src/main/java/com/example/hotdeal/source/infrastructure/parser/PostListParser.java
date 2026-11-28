package com.example.hotdeal.source.infrastructure.parser;

import java.util.List;
import java.util.Optional;

import com.example.hotdeal.source.domain.ParsedPost;

/** 소스 응답 본문 → 글 목록. HTTP 요청은 하지 않는다 (요청은 폴링 단계 담당). */
public interface PostListParser {

    /** {@code sources.code} 값. */
    String sourceCode();

    /** @throws SourceParseException 응답 형식이 예상과 달라 읽을 수 없을 때 */
    List<ParsedPost> parse(String body);

    /**
     * 누락 복구(#10)용 n페이지 주소. 페이지 개념이 없는 소스(RSS)는 empty.
     *
     * @param page 2 이상
     */
    default Optional<String> pageUrl(String firstPageUrl, int page) {
        return Optional.empty();
    }

    static String withQueryParam(String url, String name, int value) {
        return url + (url.contains("?") ? "&" : "?") + name + "=" + value;
    }
}
