package com.example.hotdeal.category.infrastructure;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.hotdeal.category.domain.SourceCategory;

public interface SourceCategoryRepository extends JpaRepository<SourceCategory, Long> {

    Optional<SourceCategory> findBySourceIdAndExternalId(Long sourceId, String externalId);

    List<SourceCategory> findBySourceId(Long sourceId);
}
