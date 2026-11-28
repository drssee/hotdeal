package com.example.hotdeal.source.infrastructure.parser;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

/** 소스 코드 → 파서. 소스는 관리자가 DB에 추가할 수 있어 파서가 없는 소스도 있을 수 있다. */
@Component
public class PostListParsers {

    private final Map<String, PostListParser> parsersBySourceCode;

    public PostListParsers(List<PostListParser> parsers) {
        // 같은 소스 코드 파서가 둘이면 어느 쪽을 쓸지 모르므로 시작 시점에 실패시킨다
        this.parsersBySourceCode = parsers.stream()
                .collect(Collectors.toUnmodifiableMap(PostListParser::sourceCode, Function.identity()));
    }

    public Optional<PostListParser> find(String sourceCode) {
        return Optional.ofNullable(parsersBySourceCode.get(sourceCode));
    }
}
