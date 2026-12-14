-- 수업 시간 바꾸기 (#119, 5.2.4). 한 회차의 시작 시각만 바꾼다. 회차 수 · 정산에는 영향이 없다.
-- 시간을 바꾼 회차 표시('· 시간 변경')와 캘린더 피드 반영에 쓴다.
ALTER TABLE `sessions`
    ADD COLUMN `time_changed_at` datetime(6) DEFAULT NULL AFTER `canceled_at`;

-- 시간 바꾸기 요청. 공유 창을 열면 REQUESTED, 보냈어요(웹훅 · 선생님 확인)를 받으면 sessions에 반영하고 APPLIED.
-- 같은 회차를 다시 요청하거나 반영할 때 검사에 걸리면 CANCELED.
CREATE TABLE `session_time_changes` (
    `id` bigint NOT NULL AUTO_INCREMENT,
    `tutoring_id` bigint NOT NULL,
    -- 반복 일정 회차를 바꿀 때
    `schedule_id` bigint DEFAULT NULL,
    -- 이미 저장된 회차(보강 등)를 바꿀 때, 또는 반영 후 생긴 회차
    `session_id` bigint DEFAULT NULL,
    -- 그 회차 날짜 (반복 일정이면 original_date)
    `target_date` date NOT NULL,
    `before_start_time` time NOT NULL,
    `before_end_time` time NOT NULL,
    `after_start_time` time NOT NULL,
    `after_end_time` time NOT NULL,
    `status` enum('REQUESTED','APPLIED','CANCELED') NOT NULL,
    `applied_at` datetime(6) DEFAULT NULL,
    `created_at` datetime(6) NOT NULL,
    `updated_at` datetime(6) NOT NULL,
    PRIMARY KEY (`id`),
    KEY `idx_session_time_changes_tutoring_status_date` (`tutoring_id`, `status`, `target_date`),
    KEY `fk_session_time_changes_schedule_id` (`schedule_id`),
    KEY `fk_session_time_changes_session_id` (`session_id`),
    CONSTRAINT `fk_session_time_changes_tutoring_id` FOREIGN KEY (`tutoring_id`) REFERENCES `tutorings` (`id`),
    CONSTRAINT `fk_session_time_changes_schedule_id` FOREIGN KEY (`schedule_id`) REFERENCES `tutoring_schedules` (`id`),
    CONSTRAINT `fk_session_time_changes_session_id` FOREIGN KEY (`session_id`) REFERENCES `sessions` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
