package com.example.hotdeal.post.infrastructure;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.example.hotdeal.post.domain.Post;

/** 수집 글 조회. 저장은 {@code PostInsertRepository}가 한다. */
public interface PostRepository extends JpaRepository<Post, Long> {

    Optional<Post> findBySourceIdAndExternalId(Long sourceId, String externalId);

    boolean existsBySourceId(Long sourceId);

    /** 주어진 글번호 중 이미 저장된 것. 누락 복구에서 "본 글이 나왔는지" 판단용 (#10). */
    @Query("select p.externalId from Post p where p.sourceId = :sourceId and p.externalId in :externalIds")
    List<String> findSeenExternalIds(@Param("sourceId") Long sourceId,
                                     @Param("externalIds") Collection<String> externalIds);
}
