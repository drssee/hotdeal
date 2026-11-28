-- 루리웹 PC 목록은 제목을 잘라서 보여줘 키워드·가격 매칭을 놓친다 → 전체 제목이 나오는 모바일 목록으로 변경
UPDATE sources SET url = 'https://m.ruliweb.com/market/board/1020' WHERE code = 'RULIWEB';
