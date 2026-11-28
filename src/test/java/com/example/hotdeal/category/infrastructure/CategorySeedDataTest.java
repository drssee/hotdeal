package com.example.hotdeal.category.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.example.hotdeal.category.domain.Category;
import com.example.hotdeal.category.domain.SourceCategory;
import com.example.hotdeal.category.domain.SourceCategoryStatus;
import com.example.hotdeal.source.infrastructure.SourceRepository;
import com.example.hotdeal.support.IntegrationTest;

/** 카테고리·소스 카테고리 초기 데이터 확인. */
@IntegrationTest
class CategorySeedDataTest {

    @Autowired
    CategoryRepository categoryRepository;

    @Autowired
    SourceCategoryRepository sourceCategoryRepository;

    @Autowired
    SourceRepository sourceRepository;

    @Test
    @DisplayName("대분류 10개 + 기타, 모두 1단계다 (#17)")
    void onlyTopLevelCategories() {
        assertThat(categoryRepository.findAll())
                .hasSize(11)
                .allSatisfy(category -> assertThat(category.getParentId()).isNull());
    }

    @Test
    @DisplayName("루리웹 'PC/가전'은 '디지털/가전'에 연결된다")
    void ruliwebPcMapped() {
        SourceCategory pc = find("RULIWEB", "11");

        assertThat(pc.getStatus()).isEqualTo(SourceCategoryStatus.MAPPED);
        assertThat(categoryName(pc)).isEqualTo("디지털/가전");
    }

    @Test
    @DisplayName("펨코 '모바일/상품권'처럼 섞인 카테고리는 '기타'에 연결된다 (#3-1)")
    void mixedCategoryGoesToEtc() {
        assertThat(find("FMKOREA", "1200454594").getCategoryId()).isEqualTo(Category.ETC_ID);
    }

    @Test
    @DisplayName("공지는 두 소스 모두 수집 제외다")
    void noticeIgnored() {
        assertThat(find("RULIWEB", "99").getStatus()).isEqualTo(SourceCategoryStatus.IGNORED);
        assertThat(find("FMKOREA", "1200490854").getStatus()).isEqualTo(SourceCategoryStatus.IGNORED);
    }

    @Test
    @DisplayName("소스 카테고리는 루리웹 17개, 펨코 13개, 클리앙 5개, 뽐뿌 0개다")
    void sourceCategoryCounts() {
        assertThat(sourceCategoryRepository.findBySourceId(sourceId("RULIWEB"))).hasSize(17);
        assertThat(sourceCategoryRepository.findBySourceId(sourceId("FMKOREA"))).hasSize(13);
        assertThat(sourceCategoryRepository.findBySourceId(sourceId("CLIEN"))).hasSize(5);
        assertThat(sourceCategoryRepository.findBySourceId(sourceId("PPOMPPU"))).isEmpty();
    }

    @Test
    @DisplayName("클리앙 카테고리는 거래 방식 분류라 전부 '기타'에 연결된다")
    void clienAllEtc() {
        assertThat(sourceCategoryRepository.findBySourceId(sourceId("CLIEN")))
                .allSatisfy(sourceCategory -> {
                    assertThat(sourceCategory.getStatus()).isEqualTo(SourceCategoryStatus.MAPPED);
                    assertThat(sourceCategory.getCategoryId()).isEqualTo(Category.ETC_ID);
                });
    }

    private SourceCategory find(String sourceCode, String externalId) {
        return sourceCategoryRepository.findBySourceIdAndExternalId(sourceId(sourceCode), externalId).orElseThrow();
    }

    private Long sourceId(String code) {
        return sourceRepository.findByCode(code).orElseThrow().getId();
    }

    private String categoryName(SourceCategory sourceCategory) {
        return categoryRepository.findById(sourceCategory.getCategoryId()).orElseThrow().getName();
    }
}
