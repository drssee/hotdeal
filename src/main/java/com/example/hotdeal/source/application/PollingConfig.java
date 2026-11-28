package com.example.hotdeal.source.application;

import java.time.Clock;

import javax.sql.DataSource;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.PlatformTransactionManager;

import com.example.hotdeal.source.infrastructure.SourceRepository;

import net.javacrumbs.shedlock.core.DefaultLockingTaskExecutor;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.core.LockingTaskExecutor;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;

/** 폴링 관련 빈: ShedLock 락과 스케줄러. */
@Configuration
public class PollingConfig {

    /** DB shedlock 테이블에 락을 기록하는 객체. */
    @Bean
    public LockProvider lockProvider(DataSource dataSource, PlatformTransactionManager transactionManager) {
        return new JdbcTemplateLockProvider(JdbcTemplateLockProvider.Configuration.builder()
                .withJdbcTemplate(new JdbcTemplate(dataSource))
                // 지정하지 않으면 ShedLock이 자체 DataSourceTransactionManager를 만드는데, 바깥에 JPA 트랜잭션이 있으면
                // 그 커넥션을 재사용해 커밋해 버린다. 앱의 트랜잭션 매니저를 넘겨 락 처리를 항상 별도 트랜잭션으로 돌린다
                .withTransactionManager(transactionManager)
                // 서버마다 시계가 조금씩 달라도 락 만료 판단이 어긋나지 않도록 DB 시각을 쓴다
                .usingDbTime()
                .build());
    }

    /** 락을 잡은 경우에만 작업을 실행해 주는 객체. */
    @Bean
    public LockingTaskExecutor lockingTaskExecutor(LockProvider lockProvider) {
        return new DefaultLockingTaskExecutor(lockProvider);
    }

    /** 테스트에서는 실제 사이트를 호출하지 않도록 끈다 (CONVENTIONS.md 2장). */
    @Configuration
    @EnableScheduling
    @ConditionalOnBooleanProperty(name = "hotdeal.polling.enabled", matchIfMissing = true)
    static class SchedulingConfig {

        @Bean
        public PollingScheduler pollingScheduler(SourceRepository sourceRepository, SourcePoller sourcePoller,
                                                 Clock clock) {
            // Executor를 빈으로 등록하면 Spring Boot 기본 applicationTaskExecutor가 꺼지므로 여기서만 만든다
            SimpleAsyncTaskExecutor executor = new SimpleAsyncTaskExecutor("poll-");
            executor.setVirtualThreads(true);
            return new PollingScheduler(sourceRepository, sourcePoller, executor, clock);
        }
    }
}
