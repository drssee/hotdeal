package com.example.hotdeal.category.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.example.hotdeal.category.domain.Category;
import com.example.hotdeal.category.domain.Classification;
import com.example.hotdeal.category.domain.SourceCategory;
import com.example.hotdeal.category.domain.SourceCategoryStatus;
import com.example.hotdeal.category.infrastructure.SourceCategoryRepository;
import com.example.hotdeal.post.domain.ClassifiedBy;
import com.example.hotdeal.source.infrastructure.SourceRepository;
import com.example.hotdeal.support.IntegrationTest;

/** 글 분류: 연결표 → 우리 카테고리, 처음 보는 카테고리 등록, 공지 제외. */
@IntegrationTest
class PostClassifierTest {

    private static final long DIGITAL_CATEGORY_ID = 2L;
    private static final String NEW_EXTERNAL_ID = "555";

    @Autowired
    PostClassifier classifier;

    @Autowired
    SourceRepository sourceRepository;

    @Autowired
    SourceCategoryRepository sourceCategoryRepository;

    @Autowired
    JdbcClient jdbcClient;

    @Test
    @DisplayName("소스에 카테고리가 없으면(뽐뿌) 기타로 분류한다")
    void noSourceCategory() {
        Classification result = classifier.classify(sourceId("PPOMPPU"), null, null).orElseThrow();

        assertThat(result.categoryId()).isEqualTo(Category.ETC_ID);
        assertThat(result.classifiedBy()).isEqualTo(ClassifiedBy.FALLBACK_ETC);
        assertThat(result.sourceCategoryId()).isNull();
    }

    @Test
    @DisplayName("연결된 소스 카테고리는 연결표의 카테고리로 분류한다 (루리웹 PC/가전 → 디지털/가전)")
    void mapped() {
        Classification result = classifier.classify(sourceId("RULIWEB"), "11", "PC/가전").orElseThrow();

        assertThat(result.categoryId()).isEqualTo(DIGITAL_CATEGORY_ID);
        assertThat(result.classifiedBy()).isEqualTo(ClassifiedBy.SOURCE_CATEGORY);
        assertThat(result.sourceCategoryId()).isEqualTo(find("RULIWEB", "11").getId());
    }

    @Test
    @DisplayName("관리자가 기타에 연결한 카테고리는 '연결표로 분류'로 남는다 (기타 비율 측정 구분, #3-1)")
    void mappedToEtc() {
        Classification result = classifier.classify(sourceId("FMKOREA"), "1200454594", "모바일/상품권").orElseThrow();

        assertThat(result.categoryId()).isEqualTo(Category.ETC_ID);
        assertThat(result.classifiedBy()).isEqualTo(ClassifiedBy.SOURCE_CATEGORY);
    }

    @Test
    @DisplayName("수집 제외 카테고리(공지)는 empty → 저장하지 않는다 (#17)")
    void ignored() {
        assertThat(classifier.classify(sourceId("RULIWEB"), "99", "공지")).isEmpty();
    }

    @Test
    @DisplayName("처음 보는 카테고리는 미연결로 등록하고 기타로 분류한다 (#3-2)")
    void unknownRegisteredAsUnmapped() {
        // when
        Classification result = classifier.classify(sourceId("RULIWEB"), NEW_EXTERNAL_ID, "신규카테").orElseThrow();

        // then
        SourceCategory registered = find("RULIWEB", NEW_EXTERNAL_ID);
        assertThat(registered.getStatus()).isEqualTo(SourceCategoryStatus.UNMAPPED);
        assertThat(registered.getName()).isEqualTo("신규카테");
        assertThat(registered.getCategoryId()).isNull();
        assertThat(result).isEqualTo(Classification.etc(registered.getId()));
    }

    @Test
    @DisplayName("같은 신규 카테고리를 여러 번 봐도 한 행만 등록된다")
    void unknownRegisteredOnce() {
        // given
        long ruliweb = sourceId("RULIWEB");
        int before = sourceCategoryRepository.findBySourceId(ruliweb).size();

        // when
        classifier.classify(ruliweb, NEW_EXTERNAL_ID, "신규카테");
        classifier.classify(ruliweb, NEW_EXTERNAL_ID, "신규카테");

        // then
        assertThat(sourceCategoryRepository.findBySourceId(ruliweb)).hasSize(before + 1);
    }

    @Test
    @DisplayName("이름을 못 뽑은 신규 카테고리는 ID를 이름으로 등록한다")
    void unknownWithoutName() {
        classifier.classify(sourceId("CLIEN"), NEW_EXTERNAL_ID, null);

        assertThat(find("CLIEN", NEW_EXTERNAL_ID).getName()).isEqualTo(NEW_EXTERNAL_ID);
    }

    @Test
    @DisplayName("이미 등록된 미연결·삭제 카테고리는 기타로 분류한다")
    void unmappedAndDeletedGoToEtc() {
        // given
        long ruliweb = sourceId("RULIWEB");
        insertSourceCategory(ruliweb, "601", SourceCategoryStatus.UNMAPPED);
        insertSourceCategory(ruliweb, "602", SourceCategoryStatus.DELETED);

        // when
        Optional<Classification> unmapped = classifier.classify(ruliweb, "601", "x");
        Optional<Classification> deleted = classifier.classify(ruliweb, "602", "y");

        // then
        assertThat(unmapped).hasValueSatisfying(c -> assertThat(c.classifiedBy()).isEqualTo(ClassifiedBy.FALLBACK_ETC));
        assertThat(deleted).hasValueSatisfying(c -> assertThat(c.categoryId()).isEqualTo(Category.ETC_ID));
    }

    private void insertSourceCategory(long sourceId, String externalId, SourceCategoryStatus status) {
        jdbcClient.sql("""
                        INSERT INTO source_categories (source_id, external_id, name, status, category_id, last_seen_at)
                        VALUES (?, ?, ?, ?, NULL, UTC_TIMESTAMP(6))
                        """)
                .params(sourceId, externalId, "테스트", status.name())
                .update();
    }

    private SourceCategory find(String sourceCode, String externalId) {
        return sourceCategoryRepository.findBySourceIdAndExternalId(sourceId(sourceCode), externalId).orElseThrow();
    }

    private long sourceId(String code) {
        return sourceRepository.findByCode(code).orElseThrow().getId();
    }
}
