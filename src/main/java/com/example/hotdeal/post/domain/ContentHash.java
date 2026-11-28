package com.example.hotdeal.post.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * 글 수정 감지(보류)용 해시. 제목 + 가격만 본다: 조회수·댓글 수 변화는 수정으로 보지 않는다 (#2-1).
 * 지금은 저장만 하고 비교는 수정 감지 기능 때 붙인다.
 */
public final class ContentHash {

    private static final String ALGORITHM = "SHA-256";

    // 제목 "A1" + 가격 23 과 제목 "A12" + 가격 3 이 같은 입력이 되지 않도록 구분자를 둔다
    private static final char SEPARATOR = '\u0000';

    private ContentHash() {
    }

    public static String of(String title, Long price) {
        String input = title + SEPARATOR + (price == null ? "" : price.toString());
        try {
            byte[] digest = MessageDigest.getInstance(ALGORITHM).digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            // SHA-256은 모든 JVM 필수 알고리즘이라 여기 올 수 없다
            throw new IllegalStateException(e);
        }
    }
}
