package com.example.hotdeal.source.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.example.hotdeal.support.IntegrationTest;

import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockingTaskExecutor;

/** 커밋 여부를 보는 테스트라 테스트 트랜잭션을 쓰지 않고 직접 정리한다. */
@IntegrationTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class PollingLockTest {

    private static final String LOCK_NAME = "poll-lock-test";
    private static final String MARKER_KEY = "test.marker";

    @Autowired
    LockingTaskExecutor lockingTaskExecutor;

    @Autowired
    TransactionTemplate transactionTemplate;

    @Autowired
    JdbcClient jdbcClient;

    @AfterEach
    void cleanUp() {
        jdbcClient.sql("DELETE FROM settings WHERE setting_key = ?").param(MARKER_KEY).update();
        // 락 행은 지우지 않고 만료만 시킨다 (ShedLock이 행 존재를 기억함)
        jdbcClient.sql("UPDATE shedlock SET lock_until = UTC_TIMESTAMP(3) - INTERVAL 1 SECOND WHERE name = ?")
                .param(LOCK_NAME).update();
    }

    @Test
    @DisplayName("트랜잭션 안에서 락을 잡아도 바깥 트랜잭션을 몰래 커밋하지 않는다")
    void lockDoesNotCommitOuterTransaction() {
        // when: 바깥 트랜잭션에서 값을 쓰고 락을 잡은 뒤 롤백한다
        transactionTemplate.executeWithoutResult(status -> {
            jdbcClient.sql("INSERT INTO settings (setting_key, value, updated_at) VALUES (?, '1', UTC_TIMESTAMP(6))")
                    .param(MARKER_KEY)
                    .update();
            lockingTaskExecutor.executeWithLock((Runnable) () -> { },
                    new LockConfiguration(Instant.now(), LOCK_NAME, Duration.ofMinutes(1), Duration.ZERO));
            status.setRollbackOnly();
        });

        // then
        Integer remaining = jdbcClient.sql("SELECT COUNT(*) FROM settings WHERE setting_key = ?")
                .param(MARKER_KEY)
                .query(Integer.class)
                .single();
        assertThat(remaining).isZero();
    }
}
