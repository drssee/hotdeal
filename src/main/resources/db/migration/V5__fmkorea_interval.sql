-- 펨코는 고빈도 요청 시 430으로 차단 (실제 확인) → 기본 주기 120초 → 300초
UPDATE sources SET base_interval_sec = 300, current_interval_sec = 300 WHERE code = 'FMKOREA';
