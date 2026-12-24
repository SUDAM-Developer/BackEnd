-- 소개서 입력 임시 저장 (#207, 11.2.1). 필수 칸을 다 채우기 전의 값을 선생님당 1개 보관한다.
-- teacher_intros는 필수 열이 NOT NULL이고 이미 만든 소개서의 입력을 담으므로 따로 둔다.
CREATE TABLE `teacher_intro_input_drafts` (
    `id` bigint NOT NULL AUTO_INCREMENT,
    `teacher_id` bigint NOT NULL,
    -- 고르지 않은 칸은 null.
    `inputs` json NOT NULL,
    `created_at` datetime(6) NOT NULL,
    `updated_at` datetime(6) NOT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_teacher_intro_input_drafts_teacher_id` (`teacher_id`),
    CONSTRAINT `fk_teacher_intro_input_drafts_teacher_id` FOREIGN KEY (`teacher_id`) REFERENCES `teacher_profiles` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
