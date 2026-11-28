package com.example.hotdeal.source.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.example.hotdeal.source.domain.Source;
import com.example.hotdeal.source.infrastructure.SourceRepository;

/** 스케줄러: 때가 된 소스를 따로 실행, 실행 중인 소스는 또 띄우지 않음, 오류가 나도 계속 동작. */
class PollingSchedulerTest {

    private static final Clock NOW = Clock.fixed(Instant.parse("2026-11-28T10:00:00Z"), ZoneOffset.UTC);

    private final SourceRepository sourceRepository = mock(SourceRepository.class);
    private final SourcePoller poller = mock(SourcePoller.class);

    @Test
    @DisplayName("때가 된 소스를 소스마다 따로 실행한다")
    void runsEachDueSource() {
        // given
        List<Source> due = List.of(source(1L, "PPOMPPU"), source(2L, "CLIEN"));
        when(sourceRepository.findDue(NOW.instant())).thenReturn(due);
        PollingScheduler scheduler = new PollingScheduler(sourceRepository, poller, Runnable::run, NOW);

        // when
        scheduler.tick();

        // then
        verify(poller).pollIfDue(1L, "PPOMPPU");
        verify(poller).pollIfDue(2L, "CLIEN");
    }

    @Test
    @DisplayName("이 서버에서 아직 실행 중인 소스는 다음 틱에 또 띄우지 않고, 끝나면 다시 띄운다")
    void skipsInFlight() {
        // given
        List<Source> due = List.of(source(1L, "RULIWEB"));
        when(sourceRepository.findDue(NOW.instant())).thenReturn(due);
        HoldingExecutor executor = new HoldingExecutor();
        PollingScheduler scheduler = new PollingScheduler(sourceRepository, poller, executor, NOW);

        // when: 첫 실행이 끝나기 전에 틱이 두 번 더 온다
        scheduler.tick();
        scheduler.tick();
        scheduler.tick();

        // then
        assertThat(executor.held).hasSize(1);

        // when: 첫 실행이 끝난 뒤 틱
        executor.runAll();
        scheduler.tick();

        // then
        assertThat(executor.held).hasSize(1);
    }

    @Test
    @DisplayName("폴링 중 예상하지 못한 오류가 나도 스케줄러는 멈추지 않고 다음 틱에 다시 시도한다")
    void survivesUnexpectedError() {
        // given
        List<Source> due = List.of(source(1L, "FMKOREA"));
        when(sourceRepository.findDue(NOW.instant())).thenReturn(due);
        when(poller.pollIfDue(any(Long.class), any(String.class))).thenThrow(new IllegalStateException("DB 장애"));
        PollingScheduler scheduler = new PollingScheduler(sourceRepository, poller, Runnable::run, NOW);

        // when / then
        assertThatCode(scheduler::tick).doesNotThrowAnyException();
        scheduler.tick();
        verify(poller, times(2)).pollIfDue(1L, "FMKOREA");
    }

    private static Source source(long id, String code) {
        Source source = mock(Source.class);
        when(source.getId()).thenReturn(id);
        when(source.getCode()).thenReturn(code);
        return source;
    }

    /** 작업을 바로 실행하지 않고 쥐고 있다가 runAll()에 실행한다 (실행 중 상태 재현). */
    private static final class HoldingExecutor implements Executor {

        private final List<Runnable> held = new ArrayList<>();

        @Override
        public void execute(Runnable command) {
            held.add(command);
        }

        void runAll() {
            List<Runnable> toRun = new ArrayList<>(held);
            held.clear();
            toRun.forEach(Runnable::run);
        }
    }
}
