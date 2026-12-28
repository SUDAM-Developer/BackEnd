-- 상담 학생 목표를 여러 개 고른다 (2차 QA, #231). [{"code": "SCHOOL_EXAM", "other": null}, …] 고른 순서.
-- 기존 행은 하나뿐인 목표를 목록 하나로 옮긴 뒤 옛 열을 지운다.
ALTER TABLE `consult_students`
    ADD COLUMN `goals` json DEFAULT NULL AFTER `current_level_other`;

UPDATE `consult_students`
SET `goals` = JSON_ARRAY(JSON_OBJECT('code', CAST(`goal` AS CHAR), 'other', `goal_other`));

ALTER TABLE `consult_students`
    MODIFY COLUMN `goals` json NOT NULL,
    DROP COLUMN `goal`,
    DROP COLUMN `goal_other`;
