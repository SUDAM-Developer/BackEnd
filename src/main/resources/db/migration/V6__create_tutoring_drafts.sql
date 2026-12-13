-- 과외 임시 저장 (#113): 두 번째 학생 구독 입금 때 입력한 과외를 저장했다가 승인 후 [이어서 만들기]로 생성한다 (1.2.2).
CREATE TABLE `tutoring_drafts` (
    `id` bigint NOT NULL AUTO_INCREMENT,
    `teacher_id` bigint NOT NULL,
    -- 과외 만들기 입력값 전체 (POST /tutorings 요청 본문과 같은 구조). 연락처가 들어 있어 탈퇴 때 행을 지운다.
    `payload` json NOT NULL,
    `student_name` varchar(10) DEFAULT NULL,
    `status` enum('SAVED','USED') NOT NULL,
    -- 임시 저장은 선생님당 1건. 사용하면 NULL이 되어 유일 제약에서 빠진다.
    `saved_key` tinyint GENERATED ALWAYS AS (if(`status` = 'SAVED', 1, NULL)) STORED,
    `used_at` datetime(6) DEFAULT NULL,
    `used_tutoring_id` bigint DEFAULT NULL,
    `created_at` datetime(6) NOT NULL,
    `updated_at` datetime(6) NOT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_tutoring_drafts_teacher_id_saved_key` (`teacher_id`, `saved_key`),
    KEY `fk_tutoring_drafts_used_tutoring_id` (`used_tutoring_id`),
    CONSTRAINT `fk_tutoring_drafts_teacher_id` FOREIGN KEY (`teacher_id`) REFERENCES `teacher_profiles` (`user_id`),
    CONSTRAINT `fk_tutoring_drafts_used_tutoring_id` FOREIGN KEY (`used_tutoring_id`) REFERENCES `tutorings` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 구독 요청 때 저장한 과외. 탈퇴로 저장본을 지워도 결제 이력은 남도록 SET NULL.
ALTER TABLE `payment_requests`
    ADD COLUMN `tutoring_draft_id` bigint DEFAULT NULL AFTER `status`,
    ADD CONSTRAINT `fk_payment_requests_tutoring_draft_id` FOREIGN KEY (`tutoring_draft_id`) REFERENCES `tutoring_drafts` (`id`) ON DELETE SET NULL;
