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
     * 글 1건의 카테고리를 정한다.
     * <pre>
     * 소스 카테고리 없음 (뽐뿌)        → 기타
     * 처음 보는 카테고리               → 미연결로 등록 후 기타
     * MAPPED (관리자가 연결함)         → 연결된 우리 카테고리
     * UNMAPPED / DELETED              → 기타 (관리자가 연결하기 전까지)
     * IGNORED (공지 등)               → empty: 글을 저장하지 않음
     * </pre>
     *
     * @param externalId 소스 카테고리 ID (루리웹 cate=21의 "21"). 소스에 카테고리가 없으면 null
     * @param name       처음 보는 카테고리를 등록할 때 쓸 이름. 없으면 ID로 대신한다
     * @return 수집 제외 카테고리(공지 등)면 empty → 글을 저장하지 않는다
     */
    @Transactional
    public Optional<Classification> classify(long sourceId, String externalId, String name) {
        // 1. 소스에 카테고리 개념이 없으면 바로 기타
        if (externalId == null) {
            return Optional.of(Classification.etc(null));
        }

        // 2. 연결표에서 소스 카테고리 조회. 없으면 `미연결`로 등록 (관리자 화면에 연결 대기로 나타남)
        //    서버 2대가 같은 새 카테고리를 동시에 봐도 한 행만 생기도록 충돌 무시 INSERT 후 다시 조회한다
        SourceCategory sourceCategory = sourceCategoryRepository.findBySourceIdAndExternalId(sourceId, externalId)
                .orElseGet(() -> {
                    String displayName = name == null || name.isBlank() ? externalId : name;
                    sourceCategoryInsertRepository.insertUnmappedIfAbsent(
                            sourceId, externalId, displayName, clock.instant());
                    return sourceCategoryRepository.findBySourceIdAndExternalId(sourceId, externalId).orElseThrow();
                });

        // 3. 연결 상태에 따라 분류
        return switch (sourceCategory.getStatus()) {
            case IGNORED -> Optional.empty();
            case MAPPED -> Optional.of(sourceCategory.getCategoryId() == null
                    ? Classification.etc(sourceCategory.getId())
                    : Classification.mapped(sourceCategory.getId(), sourceCategory.getCategoryId()));
            // 미연결·삭제된 카테고리: 관리자가 연결하기 전까지 `기타` → 키워드 매칭 (#3-2)
            case UNMAPPED, DELETED -> Optional.of(Classification.etc(sourceCategory.getId()));
        };
    }
}
