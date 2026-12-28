-- 받는 사람이 그 공유의 링크를 처음 연 시각 (#232). 지금은 근황(LESSON_UPDATE) · 숙제(HOMEWORK)만 남긴다.
-- 배포 전에 연 것은 알 수 없어 NULL로 둔다 (발송 기록 '보냄'에 남는다).
ALTER TABLE `link_shares`
    ADD COLUMN `viewed_at` datetime(6) DEFAULT NULL AFTER `sent_at`;
