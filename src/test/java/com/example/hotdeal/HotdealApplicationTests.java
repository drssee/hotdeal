package com.example.hotdeal;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.example.hotdeal.support.IntegrationTest;

/** 애플리케이션이 뜨는지 확인. */
@IntegrationTest
class HotdealApplicationTests {

    @Test
    @DisplayName("Flyway 마이그레이션 후 엔티티와 스키마가 일치해 컨텍스트가 뜬다 (ddl-auto=validate)")
    void contextLoads() {
    }
}
