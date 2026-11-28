package com.example.hotdeal.post.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.example.hotdeal.category.domain.Category;
import com.example.hotdeal.post.application.PostService.SavedPost;
import com.example.hotdeal.post.domain.ClassifiedBy;
import com.example.hotdeal.post.domain.NewPost;
import com.example.hotdeal.post.infrastructure.PostRepository;
import com.example.hotdeal.source.infrastructure.SourceRepository;
import com.example.hotdeal.support.IntegrationTest;

/** 새 글만 골라 저장하는지 확인. */
@IntegrationTest
class PostServiceTest {

    @Autowired
    PostService postService;

    @Autowired
    PostRepository postRepository;

    @Autowired
    SourceRepository sourceRepository;

    long sourceId;

    @BeforeEach
    void setUp() {
        sourceId = sourceRepository.findByCode("RULIWEB").orElseThrow().getId();
    }

    @Test
    @DisplayName("폴링 목록에 본 글과 새 글이 섞여 있으면 새 글만 돌려주고, 새 글은 롤백되지 않는다 (#2-1)")
    void returnsOnlyNewPostsFromMixedList() {
        // given: 1차 폴링에서 1, 2번 글을 봤다
        postService.saveNewPosts(List.of(post("1"), post("2")));

        // when: 2차 폴링에 새 글 3, 4번이 위에 추가됐다
        List<SavedPost> saved = postService.saveNewPosts(List.of(post("4"), post("3"), post("2"), post("1")));

        // then
        assertThat(saved).extracting(s -> s.post().externalId()).containsExactly("4", "3");
        assertThat(postRepository.count()).isEqualTo(4);
    }

    @Test
    @DisplayName("같은 폴링 목록 안에 같은 글이 두 번 있어도 한 번만 새 글로 본다")
    void duplicateWithinSameList() {
        // when
        List<SavedPost> saved = postService.saveNewPosts(List.of(post("1"), post("1")));

        // then
        assertThat(saved).hasSize(1);
        assertThat(postRepository.count()).isEqualTo(1);
    }

    private NewPost post(String externalId) {
        return new NewPost(sourceId, externalId, "글 " + externalId, null, "https://example.com/" + externalId,
                null, Category.ETC_ID, ClassifiedBy.FALLBACK_ETC, null);
    }
}
