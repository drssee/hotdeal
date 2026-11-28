package com.example.hotdeal.source.application;

import java.time.Clock;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

import com.example.hotdeal.source.domain.Source;
import com.example.hotdeal.source.infrastructure.SourceRepository;

/**
 * 짧은 주기로 "폴링할 때가 된 소스"를 찾아 소스별로 따로 실행한다.
 * 소스마다 주기가 다르고 관리자가 바꿀 수 있으므로(#9) 고정 주기 작업 대신 DB의 next_poll_at을 본다.
 * 느린 소스가 다른 소스를 막지 않도록 소스마다 별도 (가상) 스레드에서 실행한다.
 * 빈 등록은 {@code PollingConfig}에서 (폴링 끄기 설정 때문).
 */
public class PollingScheduler {

    private static final Logger log = LoggerFactory.getLogger(PollingScheduler.class);

    private final SourceRepository sourceRepository;
    private final SourcePoller sourcePoller;
    private final Executor executor;
    private final Clock clock;

    // 이 서버에서 실행 중인 소스. 끝나기 전 다음 틱에 같은 소스를 또 띄워 락 요청을 쌓지 않으려고
    private final Set<Long> inFlight = ConcurrentHashMap.newKeySet();

    public PollingScheduler(SourceRepository sourceRepository, SourcePoller sourcePoller, Executor executor,
                            Clock clock) {
        this.sourceRepository = sourceRepository;
        this.sourcePoller = sourcePoller;
        this.executor = executor;
        this.clock = clock;
    }

    /** 폴링할 때가 된 소스를 찾아 소스마다 별도 스레드에 넘긴다. 직접 폴링하지 않으므로 금방 끝난다. */
    @Scheduled(fixedDelayString = "${hotdeal.polling.tick-interval}")
    public void tick() {
        for (Source source : sourceRepository.findDue(clock.instant())) {
            long sourceId = source.getId();
            String sourceCode = source.getCode();
            if (!inFlight.add(sourceId)) {
                continue;
            }
            try {
                executor.execute(() -> run(sourceId, sourceCode));
            } catch (RuntimeException e) {
                inFlight.remove(sourceId);
                log.error("폴링 작업 시작 실패 {}", sourceCode, e);
            }
        }
    }

    /** 별도 스레드에서 실행되는 소스 1개 폴링. */
    private void run(long sourceId, String sourceCode) {
        try {
            sourcePoller.pollIfDue(sourceId, sourceCode);
        } catch (RuntimeException e) {
            // DB 장애 등. 다음 틱에 다시 시도된다
            log.error("폴링 중 예상하지 못한 오류 {}", sourceCode, e);
        } finally {
            inFlight.remove(sourceId);
        }
    }
}
