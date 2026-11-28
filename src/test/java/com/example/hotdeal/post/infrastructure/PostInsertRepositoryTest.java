package com.example.hotdeal.post.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;

import com.example.hotdeal.category.domain.Category;
import com.example.hotdeal.post.domain.ClassifiedBy;
import com.example.hotdeal.post.domain.ContentHash;
import com.example.hotdeal.post.domain.NewPost;
import com.example.hotdeal.post.domain.Post;
import com.example.hotdeal.source.infrastructure.SourceRepository;
import com.example.hotdeal.support.IntegrationTest;

/** 충돌 무시 INSERT로 새 글 / 본 글을 구분하는지 확인 (실제 MariaDB). */
@IntegrationTest
class PostInsertRepositoryTest {

    private static final Instant COLLECTED_AT = Instant.parse("2026-11-28T10:00:00Z");
    private static final Instant POSTED_AT = Instant.parse("2026-11-28T09:58:00Z");
    private static final int TITLE_MAX_LENGTH = 500;

    @Autowired
    PostInsertRepository postInsertRepository;

    @Autowired
    PostRepository postRepository;

    @Autowired
    SourceRepository sourceRepository;

    long ruliwebId;
    long clienId;

    @BeforeEach
    void setUp() {
        ruliwebId = sourceRepository.findByCode("RULIWEB").orElseThrow().getId();
        clienId = sourceRepository.findByCode("CLIEN").orElseThrow().getId();
    }

    @Test
    @DisplayName("처음 보는 글은 저장되고 id를 돌려준다")
    void insertNewPost() {
        // given
        NewPost post = post(ruliwebId, "1001", "에어팟 프로2 199,000원", 199_000L);

        // when
        Optional<Long> id = postInsertRepository.insertIfAbsent(post, COLLECTED_AT);

        // then
        assertThat(id).isPresent();
        Post saved = postRepository.findById(id.get()).orElseThrow();
        assertThat(saved.getSourceId()).isEqualTo(ruliwebId);
        assertThat(saved.getExternalId()).isEqualTo("1001");
        assertThat(saved.getTitle()).isEqualTo("에어팟 프로2 199,000원");
        assertThat(saved.getPrice()).isEqualTo(199_000L);
        assertThat(saved.getCategoryId()).isEqualTo(Category.ETC_ID);
        assertThat(saved.getClassifiedBy()).isEqualTo(ClassifiedBy.FALLBACK_ETC);
        assertThat(saved.getContentHash()).isEqualTo(ContentHash.of("에어팟 프로2 199,000원", 199_000L));
        assertThat(saved.getPostedAt()).isEqualTo(POSTED_AT);
        assertThat(saved.getCollectedAt()).isEqualTo(COLLECTED_AT);
    }

    @Test
    @DisplayName("이미 본 글(같은 소스, 같은 글번호)은 예외 없이 empty를 돌려주고 행이 늘지 않는다 (#2-1)")
    void duplicateIsIgnoredWithoutException() {
        // given
        postInsertRepository.insertIfAbsent(post(ruliwebId, "1001", "원래 제목", 10_000L), COLLECTED_AT);

        // when
        Optional<Long> second = postInsertRepository.insertIfAbsent(
                post(ruliwebId, "1001", "원래 제목", 10_000L), COLLECTED_AT.plusSeconds(60));

        // then
        assertThat(second).isEmpty();
        assertThat(postRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("이미 본 글은 제목이 바뀌어도 덮어쓰지 않는다 (수정 감지는 보류)")
    void duplicateDoesNotOverwrite() {
        // given
        postInsertRepository.insertIfAbsent(post(ruliwebId, "1001", "원래 제목", 10_000L), COLLECTED_AT);

        // when
        postInsertRepository.insertIfAbsent(post(ruliwebId, "1001", "[품절] 원래 제목", 10_000L), COLLECTED_AT);

        // then
        Post saved = postRepository.findBySourceIdAndExternalId(ruliwebId, "1001").orElseThrow();
        assertThat(saved.getTitle()).isEqualTo("원래 제목");
    }

    @Test
    @DisplayName("글번호가 같아도 소스가 다르면 다른 글이다 (#2)")
    void sameExternalIdDifferentSource() {
        // given
        postInsertRepository.insertIfAbsent(post(ruliwebId, "1001", "루리웹 글", null), COLLECTED_AT);

        // when
        Optional<Long> clienPost = postInsertRepository.insertIfAbsent(
                post(clienId, "1001", "클리앙 글", null), COLLECTED_AT);

        // then
        assertThat(clienPost).isPresent();
        assertThat(postRepository.count()).isEqualTo(2);
    }

    @Test
    @DisplayName("가격·작성 시각을 못 뽑은 글도 null로 저장된다 (#3, #14)")
    void nullableFields() {
        // given
        NewPost post = new NewPost(ruliwebId, "2002", "가격 없는 글", null, "https://example.com/2002",
                null, Category.ETC_ID, ClassifiedBy.FALLBACK_ETC, null);

        // when
        long id = postInsertRepository.insertIfAbsent(post, COLLECTED_AT).orElseThrow();

        // then
        Post saved = postRepository.findById(id).orElseThrow();
        assertThat(saved.getPrice()).isNull();
        assertThat(saved.getPostedAt()).isNull();
        assertThat(saved.getSourceCategoryId()).isNull();
    }

    @Test
    @DisplayName("Unique 충돌이 아닌 오류(제목 길이 초과)는 무시하지 않고 예외가 난다 (INSERT IGNORE를 쓰지 않는 이유)")
    void otherErrorsAreNotSwallowed() {
        // given
        NewPost tooLong = post(ruliwebId, "3003", "가".repeat(TITLE_MAX_LENGTH + 1), null);

        // when / then
        assertThatThrownBy(() -> postInsertRepository.insertIfAbsent(tooLong, COLLECTED_AT))
                .isInstanceOf(DataAccessException.class);
    }

    private static NewPost post(long sourceId, String externalId, String title, Long price) {
        return new NewPost(sourceId, externalId, title, price, "https://example.com/" + externalId,
                null, Category.ETC_ID, ClassifiedBy.FALLBACK_ETC, POSTED_AT);
    }
}
