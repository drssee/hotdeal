package com.example.hotdeal.source.domain;

import java.time.Instant;

/**
 * 소스 목록에서 뽑은 글 1건. 분류 전 단계라 우리 카테고리는 없다.
 *
 * @param price                    못 뽑으면 null
 * @param sourceCategoryExternalId 소스에 카테고리가 없으면 null (뽐뿌 RSS)
 * @param sourceCategoryName       처음 보는 카테고리를 `미연결`로 등록할 때 관리자에게 보여줄 이름 (#3-2)
 * @param postedAt                 분 단위 작성 시각을 못 뽑으면 null (#14)
 */
public record ParsedPost(
        String externalId,
        String title,
        Long price,
        String url,
        String sourceCategoryExternalId,
        String sourceCategoryName,
        Instant postedAt) {
}
