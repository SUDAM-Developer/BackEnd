-- 결제 (#111): 계좌이체 + 수담 수동 승인. 결제 요청 · 커리큘럼 이용권 · 구독.
-- consult_student_id · tutoring_draft_id는 그 테이블이 생기는 PR에서 ALTER로 더한다.

-- 소개서 전문 열림 = 묶음 결제 승인 시각 (11.5.4). 기존 행은 NULL(열리지 않음)로 둔다.
ALTER TABLE `teacher_profiles` ADD COLUMN `intro_unlocked_at` datetime(6) DEFAULT NULL;

CREATE TABLE `payment_requests` (
    `id` bigint NOT NULL AUTO_INCREMENT,
    `teacher_id` bigint NOT NULL,
    `product` enum('BUNDLE','CURRICULUM_PASS','SUBSCRIPTION') NOT NULL,
    `amount` int NOT NULL,
    `depositor_name` varchar(10) NOT NULL,
    `status` enum('PENDING','APPROVED','REJECTED') NOT NULL,
    -- 같은 상품 승인 대기는 선생님당 1건 (11.5.1). 처리되면 NULL이 되어 유일 제약에서 빠진다.
    `pending_key` varchar(20) GENERATED ALWAYS AS (if(`status` = 'PENDING', `product`, NULL)) STORED,
    `requested_at` datetime(6) NOT NULL,
    `processed_at` datetime(6) DEFAULT NULL,
    `processed_by` bigint DEFAULT NULL,
    `reject_reason` varchar(200) DEFAULT NULL,
    `admin_alerted_at` datetime(6) DEFAULT NULL,
    `created_at` datetime(6) NOT NULL,
    `updated_at` datetime(6) NOT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_payment_requests_teacher_id_pending_key` (`teacher_id`, `pending_key`),
    KEY `idx_payment_requests_status_requested_at` (`status`, `requested_at`),
    CONSTRAINT `fk_payment_requests_teacher_id` FOREIGN KEY (`teacher_id`) REFERENCES `teacher_profiles` (`user_id`),
    CONSTRAINT `fk_payment_requests_processed_by` FOREIGN KEY (`processed_by`) REFERENCES `users` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `curriculum_passes` (
    `id` bigint NOT NULL AUTO_INCREMENT,
    `teacher_id` bigint NOT NULL,
    `payment_request_id` bigint NOT NULL,
    `expires_at` datetime(6) NOT NULL,
    `extension_count` tinyint NOT NULL DEFAULT 0,
    `extended_at` datetime(6) DEFAULT NULL,
    `used_at` datetime(6) DEFAULT NULL,
    `used_student_name` varchar(10) DEFAULT NULL,
    `created_at` datetime(6) NOT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_curriculum_passes_payment_request_id` (`payment_request_id`),
    KEY `fk_curriculum_passes_teacher_id` (`teacher_id`),
    CONSTRAINT `fk_curriculum_passes_teacher_id` FOREIGN KEY (`teacher_id`) REFERENCES `teacher_profiles` (`user_id`),
    CONSTRAINT `fk_curriculum_passes_payment_request_id` FOREIGN KEY (`payment_request_id`) REFERENCES `payment_requests` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `subscriptions` (
    `id` bigint NOT NULL AUTO_INCREMENT,
    `teacher_id` bigint NOT NULL,
    `status` enum('ACTIVE','ENDED') NOT NULL,
    `started_on` date NOT NULL,
    `next_billing_on` date NOT NULL,
    `ended_at` datetime(6) DEFAULT NULL,
    `created_at` datetime(6) NOT NULL,
    `updated_at` datetime(6) NOT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_subscriptions_teacher_id` (`teacher_id`),
    KEY `idx_subscriptions_status_next_billing_on` (`status`, `next_billing_on`),
    CONSTRAINT `fk_subscriptions_teacher_id` FOREIGN KEY (`teacher_id`) REFERENCES `teacher_profiles` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
