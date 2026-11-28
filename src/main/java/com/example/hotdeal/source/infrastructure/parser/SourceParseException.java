package com.example.hotdeal.source.infrastructure.parser;

/** 소스 응답을 읽을 수 없음. 사이트 구조 변경 신호일 수 있다. */
public class SourceParseException extends RuntimeException {

    public SourceParseException(String message) {
        super(message);
    }

    public SourceParseException(String message, Throwable cause) {
        super(message, cause);
    }
}
