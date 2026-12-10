-- 보강 요청 (#92): 미인정 휴강 1건당 요청 1건. 후보는 JSON 배열로 둔다.
CREATE TABLE `makeup_requests` (
    `id` bigint NOT NULL AUTO_INCREMENT,
    `canceled_session_id` bigint NOT NULL,
    `status` enum('OTHER_DATE_REQUESTED','SELECTED','SENT') NOT NULL,
    `candidates` json NOT NULL,
    `candidates_sent_at` datetime(6) NOT NULL,
    `other_date_requested_at` datetime(6) DEFAULT NULL,
    `selected_by` bigint DEFAULT NULL,
    `selected_at` datetime(6) DEFAULT NULL,
    `makeup_session_id` bigint DEFAULT NULL,
    `created_at` datetime(6) NOT NULL,
    `updated_at` datetime(6) NOT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_makeup_requests_canceled_session_id` (`canceled_session_id`),
    UNIQUE KEY `uk_makeup_requests_makeup_session_id` (`makeup_session_id`),
    CONSTRAINT `fk_makeup_requests_canceled_session_id` FOREIGN KEY (`canceled_session_id`) REFERENCES `sessions` (`id`),
    CONSTRAINT `fk_makeup_requests_makeup_session_id` FOREIGN KEY (`makeup_session_id`) REFERENCES `sessions` (`id`),
    CONSTRAINT `fk_makeup_requests_selected_by` FOREIGN KEY (`selected_by`) REFERENCES `participants` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
