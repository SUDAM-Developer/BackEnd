-- 첫 과외 소개서 (#115, 11.2). 선생님당 1개, 다시 만들면 칸 내용을 덮어쓴다.
CREATE TABLE `teacher_intros` (
    `id` bigint NOT NULL AUTO_INCREMENT,
    `teacher_id` bigint NOT NULL,
    `school_major` varchar(24) NOT NULL,
    -- 칩 입력 6그룹 {code, other}. 각 그룹의 [기타]는 other 1~20자.
    `inputs` json NOT NULL,
    `achievement_line` varchar(80) DEFAULT NULL,
    `length_mode` enum('SHORT','NORMAL') NOT NULL DEFAULT 'NORMAL',
    -- 생성 상태 · 시각은 AI 생성 작업(B1)이 채운다.
    `ai_status` enum('PENDING','DONE','FAILED') DEFAULT NULL,
    `diagnosed_at` datetime(6) DEFAULT NULL,
    `generated_at` datetime(6) DEFAULT NULL,
    `copied_at` datetime(6) DEFAULT NULL,
    `created_at` datetime(6) NOT NULL,
    `updated_at` datetime(6) NOT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_teacher_intros_teacher_id` (`teacher_id`),
    CONSTRAINT `fk_teacher_intros_teacher_id` FOREIGN KEY (`teacher_id`) REFERENCES `teacher_profiles` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 소개서 칸 (8칸). 결제 승인 전에는 관리 방식 칸 본문만 응답에 넣는다 (11.2.3).
CREATE TABLE `teacher_intro_sections` (
    `id` bigint NOT NULL AUTO_INCREMENT,
    `intro_id` bigint NOT NULL,
    `section_key` enum('HEADLINE','ABOUT','STYLE','FIT','CURRICULUM','CARE','PROOF','GUIDE') NOT NULL,
    `sort_order` tinyint NOT NULL,
    `body` text NOT NULL,
    `is_ai_draft` bit(1) NOT NULL DEFAULT b'1',
    `fill_status` enum('FILLED','SUDAM_FILLS','BETTER_IF_WRITTEN') NOT NULL,
    `created_at` datetime(6) NOT NULL,
    `updated_at` datetime(6) NOT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_teacher_intro_sections_intro_id_section_key` (`intro_id`, `section_key`),
    CONSTRAINT `fk_teacher_intro_sections_intro_id` FOREIGN KEY (`intro_id`) REFERENCES `teacher_intros` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
