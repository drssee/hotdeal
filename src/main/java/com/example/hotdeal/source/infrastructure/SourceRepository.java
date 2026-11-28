package com.example.hotdeal.source.infrastructure;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.example.hotdeal.source.domain.Source;

/** 소스 조회. */
public interface SourceRepository extends JpaRepository<Source, Long> {

    Optional<Source> findByCode(String code);

    /** 켜져 있고 다음 폴링 시각이 지난 소스. */
    @Query("""
            select s from Source s
            where s.enabled = true and (s.nextPollAt is null or s.nextPollAt <= :now)
            order by s.id
            """)
    List<Source> findDue(@Param("now") Instant now);
}
