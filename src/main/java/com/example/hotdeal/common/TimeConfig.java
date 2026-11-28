package com.example.hotdeal.common;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 현재 시각용 Clock 빈. 테스트에서 고정 시각으로 바꿔 끼우려고 주입받아 쓴다. */
@Configuration
public class TimeConfig {

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
