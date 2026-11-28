package com.example.hotdeal.post.infrastructure;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import com.example.hotdeal.post.domain.NewPost;

/**
 * 새 글 감지 (#2, #2-1). Unique 충돌은 평소 흐름이라 예외 없이 처리한다.
 * INSERT IGNORE는 값 잘림 같은 다른 오류까지 삼키므로 쓰지 않는다. MariaDB 전용 문법 → DB 교체 시 이 쿼리만 바꾼다.
 */
@Repository
public class PostInsertRepository {

    private static final String INSERT_IF_ABSENT = """
            INSERT INTO posts (source_id, external_id, title, price, url, source_category_id, category_id,
                               classified_by, content_hash, posted_at, collected_at)
            VALUES (:sourceId, :externalId, :title, :price, :url, :sourceCategoryId, :categoryId,
                    :classifiedBy, :contentHash, :postedAt, :collectedAt)
            ON DUPLICATE KEY UPDATE id = id
            """;

    private final JdbcClient jdbcClient;

    public PostInsertRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 글 1건을 "없으면 저장"한다.
     * <pre>
     * 새 글     → INSERT 성공 → DB가 새 id 생성 → keyHolder에 id가 담김 → 그 id 반환
     * 이미 본 글 → (source_id, external_id) Unique 충돌 → UPDATE id = id (아무것도 안 바뀜)
     *            → 새 id 없음 → keyHolder 비어 있음 → empty 반환
     * </pre>
     *
     * @return 새 글이면 저장된 id, 이미 본 글이면 empty
     */
    public Optional<Long> insertIfAbsent(NewPost post, Instant collectedAt) {
        // DB가 새로 만든 id를 받아올 빈 상자 (JDBC getGeneratedKeys)
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcClient.sql(INSERT_IF_ABSENT)
                .param("sourceId", post.sourceId())
                .param("externalId", post.externalId())
                .param("title", post.title())
                .param("price", post.price())
                .param("url", post.url())
                .param("sourceCategoryId", post.sourceCategoryId())
                .param("categoryId", post.categoryId())
                .param("classifiedBy", post.classifiedBy().name())
                .param("contentHash", post.contentHash())
                .param("postedAt", toUtcDateTime(post.postedAt()))
                .param("collectedAt", toUtcDateTime(collectedAt))
                .update(keyHolder, "id");
        // MariaDB 드라이버는 기본이 "찾은 행" 수라 이미 본 글도 1행을 돌려준다. 행 수 대신 생성된 id 유무로 판단한다.
        // (useAffectedRows=true로 바꾸면 값이 같은 UPDATE가 0행이 되어 JPA 낙관적 락 판정에 영향이 가므로 쓰지 않음)
        Number generatedId = keyHolder.getKey();
        return Optional.ofNullable(generatedId).map(Number::longValue);
    }

    // Timestamp.from은 JVM 시간대로 DATETIME을 쓴다. JPA(hibernate.jdbc.time_zone=UTC)와 맞추려고 UTC 벽시계 값으로 넘긴다
    private static LocalDateTime toUtcDateTime(Instant instant) {
        return instant == null ? null : LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}
