package com.example.hotdeal.source.domain;

import java.time.Instant;

/** 폴링 1회 후 소스에 반영할 다음 일정. */
public record PollSchedule(int currentIntervalSec, int consecutiveFailures, Instant nextPollAt) {
}
