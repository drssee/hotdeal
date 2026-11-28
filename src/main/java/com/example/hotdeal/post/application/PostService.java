package com.example.hotdeal.post.application;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.hotdeal.post.domain.NewPost;
import com.example.hotdeal.post.infrastructure.PostInsertRepository;

/** 수집 글 저장. */
@Service
public class PostService {

    private final PostInsertRepository postInsertRepository;
    private final Clock clock;

    public PostService(PostInsertRepository postInsertRepository, Clock clock) {
        this.postInsertRepository = postInsertRepository;
        this.clock = clock;
    }

    /**
     * 폴링 1회분 글을 저장하고 처음 본 글만 돌려준다. 이미 본 글은 예외 없이 건너뛰므로
     * 같은 트랜잭션의 새 글이 함께 롤백되지 않는다 (#2-1).
     */
    @Transactional
    public List<SavedPost> saveNewPosts(List<NewPost> posts) {
        Instant collectedAt = clock.instant();
        List<SavedPost> saved = new ArrayList<>();
        for (NewPost post : posts) {
            postInsertRepository.insertIfAbsent(post, collectedAt)
                    .ifPresent(id -> saved.add(new SavedPost(id, post)));
        }
        return saved;
    }

    public record SavedPost(long id, NewPost post) {
    }
}
