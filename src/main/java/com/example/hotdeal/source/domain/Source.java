package com.example.hotdeal.source.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** 수집 소스와 폴링 일정 (#9). 주기·사용 여부는 관리자가 DB에서 바꾼다. */
@Entity
@Table(name = "sources")
public class Source {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 30)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private FetchType fetchType;

    @Column(nullable = false, length = 1000)
    private String url;

    @Column(nullable = false)
    private boolean enabled;

    @Column(name = "base_interval_sec", nullable = false)
    private int baseIntervalSec;

    @Column(name = "current_interval_sec", nullable = false)
    private int currentIntervalSec;

    @Column(nullable = false)
    private int consecutiveFailures;

    @Column(nullable = false)
    private int maxRecoveryPages;

    private Instant nextPollAt;

    protected Source() {
    }

    /** 다음 폴링 시각이 없으면(처음 실행) 바로 폴링한다. */
    public boolean isDue(Instant now) {
        // isDue true = 폴링을 해야한다
        return enabled && (nextPollAt == null || !nextPollAt.isAfter(now));
    }

    /** 폴링 결과로 계산한 다음 일정을 반영한다. */
    public void applySchedule(PollSchedule schedule) {
        this.currentIntervalSec = schedule.currentIntervalSec();
        this.consecutiveFailures = schedule.consecutiveFailures();
        this.nextPollAt = schedule.nextPollAt();
    }

    public Long getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public FetchType getFetchType() {
        return fetchType;
    }

    public String getUrl() {
        return url;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public int getBaseIntervalSec() {
        return baseIntervalSec;
    }

    public int getCurrentIntervalSec() {
        return currentIntervalSec;
    }

    public int getConsecutiveFailures() {
        return consecutiveFailures;
    }

    public int getMaxRecoveryPages() {
        return maxRecoveryPages;
    }

    public Instant getNextPollAt() {
        return nextPollAt;
    }
}
