package com.example.hotdeal.support;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

/**
 * 실제 MariaDB(Testcontainers) + 전체 컨텍스트. 각 테스트는 롤백되어 서로 데이터를 공유하지 않는다.
 * 스케줄 폴링은 꺼서 실제 사이트를 호출하지 않는다.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(properties = "hotdeal.polling.enabled=false")
@Import(TestcontainersConfiguration.class)
@Transactional
public @interface IntegrationTest {
}
