package com.example.hotdeal.source.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.example.hotdeal.category.domain.Category;
import com.example.hotdeal.category.infrastructure.CategoryRepository;
import com.example.hotdeal.source.domain.FetchType;
import com.example.hotdeal.source.domain.Source;
import com.example.hotdeal.support.IntegrationTest;

/** 소스 초기 데이터와 소스별 기본값(주기, 복구 페이지 수). */
@IntegrationTest
class SeedDataTest {

    @Autowired
    SourceRepository sourceRepository;

    @Autowired
    CategoryRepository categoryRepository;

    @Test
    @DisplayName("초기 소스 4개가 들어 있다")
    void sourcesSeeded() {
        assertThat(sourceRepository.findAll())
                .extracting(Source::getCode)
                .containsExactlyInAnyOrder("PPOMPPU", "RULIWEB", "CLIEN", "FMKOREA");
    }

    @Test
    @DisplayName("뽐뿌는 RSS이고 다음 페이지가 없어 복구 페이지 수가 0이다 (#10)")
    void ppomppuHasNoRecovery() {
        Source ppomppu = sourceRepository.findByCode("PPOMPPU").orElseThrow();

        assertThat(ppomppu.getFetchType()).isEqualTo(FetchType.RSS);
        assertThat(ppomppu.getMaxRecoveryPages()).isZero();
    }

    @Test
    @DisplayName("펨코는 고빈도 차단(430) 때문에 기본 주기가 300초다")
    void fmkoreaInterval() {
        Source fmkorea = sourceRepository.findByCode("FMKOREA").orElseThrow();

        assertThat(fmkorea.getBaseIntervalSec()).isEqualTo(300);
        assertThat(fmkorea.getCurrentIntervalSec()).isEqualTo(300);
    }

    @Test
    @DisplayName("'기타' 카테고리가 고정 ID로 존재한다 (#3)")
    void etcCategoryExists() {
        Category etc = categoryRepository.findById(Category.ETC_ID).orElseThrow();

        assertThat(etc.getName()).isEqualTo("기타");
        assertThat(etc.isEtc()).isTrue();
        assertThat(etc.getParentId()).isNull();
    }
}
