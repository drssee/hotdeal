-- 초기 수집 소스. 주기 등은 관리자 화면에서 변경 (#9, #11)
-- 뽐뿌 RSS는 다음 페이지가 없어 복구 불가 → max_recovery_pages = 0 (#10)
INSERT INTO sources (code, name, fetch_type, url, enabled, base_interval_sec, current_interval_sec,
                     consecutive_failures, max_recovery_pages, next_poll_at)
VALUES ('PPOMPPU', '뽐뿌', 'RSS', 'https://www.ppomppu.co.kr/rss.php?id=ppomppu', TRUE, 60, 60, 0, 0, NULL),
       ('RULIWEB', '루리웹 핫딜', 'HTML', 'https://bbs.ruliweb.com/market/board/1020', TRUE, 60, 60, 0, 5, NULL),
       ('CLIEN', '클리앙 알뜰구매', 'HTML', 'https://www.clien.net/service/board/jirum', TRUE, 60, 60, 0, 5, NULL),
       ('FMKOREA', '에펨코리아 핫딜', 'HTML', 'https://www.fmkorea.com/hotdeal', TRUE, 120, 120, 0, 5, NULL);
