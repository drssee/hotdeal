package com.example.hotdeal.source.domain;

/** 폴링 실패 종류 (#9). 종류마다 간격을 늘리는 규칙이 다르다. */
public enum PollFailure {

    /** 403·429: 요청이 많다는 신호 → 바로 간격을 늘린다. */
    BLOCKED,

    /** 5xx·타임아웃·연결 오류·읽을 수 없는 응답: 일시적일 수 있어 연속 N회부터 간격을 늘린다. */
    TRANSIENT
}
