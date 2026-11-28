-- 우리 카테고리: MVP는 대분류만 사용 (#17). '기타'(id=1)는 V1에서 생성
INSERT INTO categories (id, parent_id, name)
VALUES (2, NULL, '디지털/가전'),
       (3, NULL, '게임'),
       (4, NULL, '식품'),
       (5, NULL, '패션'),
       (6, NULL, '뷰티'),
       (7, NULL, '생활/인테리어'),
       (8, NULL, '육아'),
       (9, NULL, '취미/레저'),
       (10, NULL, '도서'),
       (11, NULL, '상품권/이용권');

-- 소스 카테고리 연결 (#3-2). external_id = 소스의 카테고리 ID. 공지는 수집 제외(IGNORED)
-- 뽐뿌 RSS는 카테고리 정보가 없어 연결 대상 없음 → 뽐뿌 글은 항상 '기타'
INSERT INTO source_categories (source_id, external_id, name, status, category_id, last_seen_at)
SELECT s.id, m.external_id, m.name, m.status, m.category_id, UTC_TIMESTAMP(6)
FROM sources s
         JOIN (SELECT 'RULIWEB' AS code, '11' AS external_id, 'PC/가전' AS name, 'MAPPED' AS status, 2 AS category_id
               UNION ALL SELECT 'RULIWEB', '32', 'A/V', 'MAPPED', 2
               UNION ALL SELECT 'RULIWEB', '77', 'VR', 'MAPPED', 2
               UNION ALL SELECT 'RULIWEB', '16', '휴대폰', 'MAPPED', 2
               UNION ALL SELECT 'RULIWEB', '2', '게임S/W', 'MAPPED', 3
               UNION ALL SELECT 'RULIWEB', '1', '게임H/W', 'MAPPED', 3
               UNION ALL SELECT 'RULIWEB', '12', '음식', 'MAPPED', 4
               UNION ALL SELECT 'RULIWEB', '13', '의류', 'MAPPED', 5
               UNION ALL SELECT 'RULIWEB', '19', '화장품', 'MAPPED', 6
               UNION ALL SELECT 'RULIWEB', '17', '생활용품', 'MAPPED', 7
               UNION ALL SELECT 'RULIWEB', '14', '인테리어', 'MAPPED', 7
               UNION ALL SELECT 'RULIWEB', '18', '육아용품', 'MAPPED', 8
               UNION ALL SELECT 'RULIWEB', '21', '취미용품', 'MAPPED', 9
               UNION ALL SELECT 'RULIWEB', '15', '레저용품', 'MAPPED', 9
               UNION ALL SELECT 'RULIWEB', '20', '도서', 'MAPPED', 10
               UNION ALL SELECT 'RULIWEB', '31', '상품권', 'MAPPED', 11
               UNION ALL SELECT 'RULIWEB', '99', '공지', 'IGNORED', NULL
               UNION ALL SELECT 'FMKOREA', '1254381811', 'PC제품', 'MAPPED', 2
               UNION ALL SELECT 'FMKOREA', '1196845148', '가전제품', 'MAPPED', 2
               UNION ALL SELECT 'FMKOREA', '1196844901', 'SW/게임', 'MAPPED', 3
               UNION ALL SELECT 'FMKOREA', '1196844726', '먹거리', 'MAPPED', 4
               UNION ALL SELECT 'FMKOREA', '1196845284', '의류', 'MAPPED', 5
               UNION ALL SELECT 'FMKOREA', '1200453691', '화장품', 'MAPPED', 6
               UNION ALL SELECT 'FMKOREA', '1254371833', '생활용품', 'MAPPED', 7
               UNION ALL SELECT 'FMKOREA', '1254448931', '패키지/이용권', 'MAPPED', 11
               UNION ALL SELECT 'FMKOREA', '1196367767', '기타', 'MAPPED', 1
               UNION ALL SELECT 'FMKOREA', '1268060631', '세일정보', 'MAPPED', 1
               UNION ALL SELECT 'FMKOREA', '1200503163', '해외핫딜', 'MAPPED', 1
               UNION ALL SELECT 'FMKOREA', '1200454594', '모바일/상품권', 'MAPPED', 1
               UNION ALL SELECT 'FMKOREA', '1200490854', '공지', 'IGNORED', NULL
               -- 클리앙은 상품 종류가 아니라 거래 방식 분류 → 전부 '기타'
               UNION ALL SELECT 'CLIEN', '1000236', '상품정보', 'MAPPED', 1
               UNION ALL SELECT 'CLIEN', '1000238', '오프라인정보', 'MAPPED', 1
               UNION ALL SELECT 'CLIEN', '1000240', '이벤트정보', 'MAPPED', 1
               UNION ALL SELECT 'CLIEN', '1000239', '공동구매정보', 'MAPPED', 1
               UNION ALL SELECT 'CLIEN', '1000237', '해외구매정보', 'MAPPED', 1) m
              ON s.code = m.code;
