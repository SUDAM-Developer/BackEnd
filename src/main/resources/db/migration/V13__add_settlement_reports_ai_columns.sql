-- 정산 리포트 AI 코멘트 초안 (#146). 새 리포트는 PENDING(기록이 부족하면 SKIPPED)으로 시작한다.
ALTER TABLE settlement_reports
    ADD COLUMN ai_draft_comment text NULL,
    ADD COLUMN ai_softened_sentences json NULL,
    ADD COLUMN ai_status enum('PENDING','DONE','FAILED','SKIPPED') NOT NULL DEFAULT 'PENDING',
    ADD COLUMN ai_generated_at datetime(6) NULL;

-- 기존 리포트는 정산이 끝나 자동 생성이 다시 돌지 않는다.
-- 코멘트가 있으면 DONE, 없으면 FAILED(빈칸 + 직접 작성 안내)로 둔다.
UPDATE settlement_reports
SET ai_status = IF(comment IS NULL, 'FAILED', 'DONE');

-- 시드의 AI 초안은 원본으로도 남겨, 선생님이 고쳤는지(AI_EDITED) 비교할 수 있게 한다.
UPDATE settlement_reports
SET ai_draft_comment = comment
WHERE comment_source = 'AI_DRAFT';
