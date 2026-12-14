-- 선생님 일정 (#117, 5.1.3). 수업 외에 챙길 날. 회차 · 정산에는 영향이 없다.
CREATE TABLE `teacher_events` (
    `id` bigint NOT NULL AUTO_INCREMENT,
    `teacher_id` bigint NOT NULL,
    -- '학생 없이'면 NULL
    `tutoring_id` bigint DEFAULT NULL,
    `category` enum('EXAM','TEXTBOOK_FEE','BIRTHDAY','CONSULT','ETC') NOT NULL,
    `event_date` date NOT NULL,
    -- 학부모 링크 · 캘린더 피드에는 보내지 않는다.
    `memo` varchar(40) DEFAULT NULL,
    `share_with_parent` bit(1) NOT NULL DEFAULT b'0',
    `created_at` datetime(6) NOT NULL,
    `updated_at` datetime(6) NOT NULL,
    `deleted_at` datetime(6) DEFAULT NULL,
    PRIMARY KEY (`id`),
    KEY `idx_teacher_events_teacher_date` (`teacher_id`, `event_date`),
    KEY `idx_teacher_events_tutoring_share_date` (`tutoring_id`, `share_with_parent`, `event_date`),
    CONSTRAINT `fk_teacher_events_teacher_id` FOREIGN KEY (`teacher_id`) REFERENCES `teacher_profiles` (`user_id`),
    CONSTRAINT `fk_teacher_events_tutoring_id` FOREIGN KEY (`tutoring_id`) REFERENCES `tutorings` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 캘린더 구독 (#117, 5.1.2 · 9.2.3). ICS 피드 URL의 토큰. 주인마다 살아 있는 토큰은 1개.
-- 수업 계획서 구독(PLAN)의 curriculum_id는 커리큘럼 테이블이 생기는 PR에서 더한다.
CREATE TABLE `calendar_subscriptions` (
    `id` bigint NOT NULL AUTO_INCREMENT,
    `owner_type` enum('TEACHER','PARTICIPANT','PLAN') NOT NULL,
    `teacher_id` bigint DEFAULT NULL,
    `participant_id` bigint DEFAULT NULL,
    `token` varchar(64) NOT NULL,
    `active_key` varchar(40) GENERATED ALWAYS AS (if(`revoked_at` IS NULL, concat(`owner_type`, ':', coalesce(`teacher_id`, `participant_id`)), NULL)) STORED,
    `issued_at` datetime(6) NOT NULL,
    `revoked_at` datetime(6) DEFAULT NULL,
    `last_fetched_at` datetime(6) DEFAULT NULL,
    `created_at` datetime(6) NOT NULL,
    `updated_at` datetime(6) NOT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_calendar_subscriptions_token` (`token`),
    UNIQUE KEY `uk_calendar_subscriptions_active_key` (`active_key`),
    KEY `fk_calendar_subscriptions_teacher_id` (`teacher_id`),
    KEY `fk_calendar_subscriptions_participant_id` (`participant_id`),
    CONSTRAINT `fk_calendar_subscriptions_teacher_id` FOREIGN KEY (`teacher_id`) REFERENCES `teacher_profiles` (`user_id`),
    CONSTRAINT `fk_calendar_subscriptions_participant_id` FOREIGN KEY (`participant_id`) REFERENCES `participants` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
