-- 커리큘럼 (#149, 11.4.1 T-27). 상담 학생 1명당 1개. [다시 만들기]는 같은 행을 덮어쓴다 (이용권 추가 차감 없음).
-- 이번에는 상담 학생에서만 만든다. ERD의 '이미 과외 중인 학생'(consult_student_id 없이 tutoring_id만)은 다음 작업이다.
CREATE TABLE `curricula` (
    `id` bigint NOT NULL AUTO_INCREMENT,
    `teacher_id` bigint NOT NULL,
    `consult_student_id` bigint NOT NULL,
    -- 11.4.3으로 과외를 만들면 연결한다 (B2-b).
    `tutoring_id` bigint DEFAULT NULL,
    -- 처음 생성에 성공할 때 쓴 이용권 (11.5.3). 다시 만들기는 차감하지 않는다.
    `pass_id` bigint DEFAULT NULL,
    -- 목표 한 줄 '중위권 → 12월 기말고사 내신 대비'
    `goal` varchar(100) DEFAULT NULL,
    `total_weeks` tinyint NOT NULL,
    `lessons_per_week` tinyint NOT NULL,
    `minutes_per_lesson` smallint NOT NULL,
    -- 한 번 수업 구성 [{"part":"숙제 확인","minutes":10}, …]
    `lesson_structure` json DEFAULT NULL,
    -- 과외 만들기 미리 채움: 요일 · 시간 · 정산 회차 · 선불 · 수업료 예시
    `suggestion` json DEFAULT NULL,
    -- 상담 메모 반영 문구 (✓ 목록)
    `memo_reflections` json DEFAULT NULL,
    `ai_status` enum('PENDING','DONE','FAILED') DEFAULT NULL,
    `is_ai_draft` bit(1) NOT NULL DEFAULT b'1',
    -- 처음 생성에 성공한 시각. 준비 카드 ② '커리큘럼을 받음'의 기준.
    `generated_at` datetime(6) DEFAULT NULL,
    -- 선생님이 주교재 · 기간별 계획을 고친 시각. 수업 계획서 '선생님이 계획을 수정했어요'(9.2.5)에 쓴다.
    `content_updated_at` datetime(6) DEFAULT NULL,
    -- [이 커리큘럼으로 과외 만들기]를 누른 시각 (준비 카드 ③, B2-b)
    `handed_off_at` datetime(6) DEFAULT NULL,
    -- 수업 계획서 링크 (B2-c)
    `plan_token` varchar(64) DEFAULT NULL,
    `plan_token_issued_at` datetime(6) DEFAULT NULL,
    `plan_shared_at` datetime(6) DEFAULT NULL,
    `created_at` datetime(6) NOT NULL,
    `updated_at` datetime(6) NOT NULL,
    `deleted_at` datetime(6) DEFAULT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_curricula_consult_student_id` (`consult_student_id`),
    UNIQUE KEY `uk_curricula_tutoring_id` (`tutoring_id`),
    UNIQUE KEY `uk_curricula_pass_id` (`pass_id`),
    UNIQUE KEY `uk_curricula_plan_token` (`plan_token`),
    KEY `idx_curricula_teacher_id` (`teacher_id`),
    CONSTRAINT `fk_curricula_teacher_id` FOREIGN KEY (`teacher_id`) REFERENCES `teacher_profiles` (`user_id`),
    CONSTRAINT `fk_curricula_consult_student_id` FOREIGN KEY (`consult_student_id`) REFERENCES `consult_students` (`id`),
    CONSTRAINT `fk_curricula_tutoring_id` FOREIGN KEY (`tutoring_id`) REFERENCES `tutorings` (`id`),
    CONSTRAINT `fk_curricula_pass_id` FOREIGN KEY (`pass_id`) REFERENCES `curriculum_passes` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 기간별 계획 (P0는 4단계 고정, 총 4주 미만이면 주 수만큼). [다시 만들기]는 sort_order 기준으로 제자리에서 덮어쓴다.
CREATE TABLE `curriculum_stages` (
    `id` bigint NOT NULL AUTO_INCREMENT,
    `curriculum_id` bigint NOT NULL,
    `sort_order` tinyint NOT NULL,
    `weeks` tinyint NOT NULL,
    -- '1~2주'
    `period_label` varchar(20) NOT NULL,
    `name` varchar(30) NOT NULL,
    `content` varchar(200) NOT NULL,
    `progress_text` varchar(50) DEFAULT NULL,
    `created_at` datetime(6) NOT NULL,
    `updated_at` datetime(6) NOT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_curriculum_stages_curriculum_id_sort_order` (`curriculum_id`, `sort_order`),
    CONSTRAINT `fk_curriculum_stages_curriculum_id` FOREIGN KEY (`curriculum_id`) REFERENCES `curricula` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 교재: 주교재 후보 2개(AI 추천) + 부교재 1개. 교재 내용 · 목차는 저장하지 않는다 (저작권).
CREATE TABLE `curriculum_textbooks` (
    `id` bigint NOT NULL AUTO_INCREMENT,
    `curriculum_id` bigint NOT NULL,
    `name` varchar(20) NOT NULL,
    `role` enum('MAIN_CANDIDATE','SUB') NOT NULL,
    -- 고른 주교재 (후보 중 1개만, 앱 검증)
    `is_selected` bit(1) NOT NULL DEFAULT b'0',
    `progress_unit` enum('UNIT','SECTION','CHAPTER','PAGE','ROUND','CUSTOM') NOT NULL,
    `custom_unit_label` varchar(5) DEFAULT NULL,
    `sort_order` tinyint NOT NULL,
    `created_at` datetime(6) NOT NULL,
    `updated_at` datetime(6) NOT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_curriculum_textbooks_curriculum_id_sort_order` (`curriculum_id`, `sort_order`),
    CONSTRAINT `fk_curriculum_textbooks_curriculum_id` FOREIGN KEY (`curriculum_id`) REFERENCES `curricula` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 커리큘럼 진입(11.3.1)에서 온 결제. 승인 후 [커리큘럼 받기]가 이 학생으로 바로 만든다.
-- 탈퇴로 상담 학생을 지워도 결제 이력은 남도록 SET NULL.
ALTER TABLE `payment_requests`
    ADD COLUMN `consult_student_id` bigint DEFAULT NULL AFTER `tutoring_draft_id`,
    ADD CONSTRAINT `fk_payment_requests_consult_student_id` FOREIGN KEY (`consult_student_id`) REFERENCES `consult_students` (`id`) ON DELETE SET NULL;
