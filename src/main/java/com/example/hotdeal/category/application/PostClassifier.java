package com.example.hotdeal.category.application;

import java.time.Clock;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.hotdeal.category.domain.Classification;
import com.example.hotdeal.category.domain.SourceCategory;
import com.example.hotdeal.category.infrastructure.SourceCategoryInsertRepository;
import com.example.hotdeal.category.infrastructure.SourceCategoryRepository;

/**
 * 규칙 기반 분류 (#3-1): 소스 카테고리 연결표로 분류하고, 연결이 없으면 `기타`.
 * 확실할 때만 카테고리를 붙인다. `기타` 글은 키워드만으로 매칭되므로 알림이 빠지지 않는다.
 */
@Service
public class PostClassifier {

    private final SourceCategoryRepository sourceCategoryRepository;
    private final SourceCategoryInsertRepository sourceCategoryInsertRepository;
    private final Clock clock;

    public PostClassifier(SourceCategoryRepository sourceCategoryRepository,
                          SourceCategoryInsertRepository sourceCategoryInsertRepository,
                          Clock clock) {
        this.sourceCategoryRepository = sourceCategoryRepository;
        this.sourceCategoryInsertRepository = sourceCategoryInsertRepository;
        this.clock = clock;
    }

    /**
     * @param externalId 소스 카테고리 ID. 소스에 카테고리가 없으면 null
     * @param name       처음 보는 카테고리를 등록할 때 쓸 이름. 없으면 ID로 대신한다
     * @return 수집 제외 카테고리(공지 등)면 empty → 글을 저장하지 않는다
     */
    @Transactional
    public Optional<Classification> classify(long sourceId, String externalId, String name) {
        if (externalId == null) {
            return Optional.of(Classification.etc(null));
        }
        SourceCategory sourceCategory = findOrRegisterUnmapped(sourceId, externalId, name);
        return switch (sourceCategory.getStatus()) {
            case IGNORED -> Optional.empty();
            case MAPPED -> Optional.of(sourceCategory.getCategoryId() == null
                    ? Classification.etc(sourceCategory.getId())
                    : Classification.mapped(sourceCategory.getId(), sourceCategory.getCategoryId()));
            // 미연결·삭제된 카테고리: 관리자가 연결하기 전까지 `기타` → 키워드 매칭 (#3-2)
            case UNMAPPED, DELETED -> Optional.of(Classification.etc(sourceCategory.getId()));
        };
    }

    private SourceCategory findOrRegisterUnmapped(long sourceId, String externalId, String name) {
        return sourceCategoryRepository.findBySourceIdAndExternalId(sourceId, externalId).orElseGet(() -> {
            String displayName = name == null || name.isBlank() ? externalId : name;
            sourceCategoryInsertRepository.insertUnmappedIfAbsent(sourceId, externalId, displayName, clock.instant());
            return sourceCategoryRepository.findBySourceIdAndExternalId(sourceId, externalId).orElseThrow();
        });
    }
}
