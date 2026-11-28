package com.example.hotdeal.post.infrastructure;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.hotdeal.post.domain.Post;

public interface PostRepository extends JpaRepository<Post, Long> {

    Optional<Post> findBySourceIdAndExternalId(Long sourceId, String externalId);
}
