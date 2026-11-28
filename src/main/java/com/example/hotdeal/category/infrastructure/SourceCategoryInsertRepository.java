package com.example.hotdeal.category.infrastructure;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.example.hotdeal.category.domain.SourceCategoryStatus;

/** 처음 보는 소스 카테고리를 `미연결`로 등록 (#3-2). 서버 2대가 동시에 봐도 한 행만 생기도록 충돌 무시 INSERT (#2-1). */
@Repository
public class SourceCategoryInsertRepository {

    private static final String INSERT_UNMAPPED_IF_ABSENT = """
            INSERT INTO source_categories (source_id, external_id, name, status, category_id, last_seen_at)
            VALUES (:sourceId, :externalId, :name, :status, NULL, :lastSeenAt)
            ON DUPLICATE KEY UPDATE id = id
            """;

    private final JdbcClient jdbcClient;

    public SourceCategoryInsertRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public void insertUnmappedIfAbsent(long sourceId, String externalId, String name, Instant seenAt) {
        jdbcClient.sql(INSERT_UNMAPPED_IF_ABSENT)
                .param("sourceId", sourceId)
                .param("externalId", externalId)
                .param("name", name)
                .param("status", SourceCategoryStatus.UNMAPPED.name())
                // JPA(hibernate.jdbc.time_zone=UTC)와 같은 기준으로 저장
                .param("lastSeenAt", LocalDateTime.ofInstant(seenAt, ZoneOffset.UTC))
                .update();
    }
}
