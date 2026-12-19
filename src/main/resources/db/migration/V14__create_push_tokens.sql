-- 선생님 웹 푸시 토큰 (#161, 8.2.1). 한 사람이 여러 기기에서 허용할 수 있어 1:N. 해제해도 행은 지우지 않는다.
CREATE TABLE `push_tokens` (
    `id` bigint NOT NULL AUTO_INCREMENT,
    `user_id` bigint NOT NULL,
    `token` varchar(255) NOT NULL,
    `platform` enum('WEB','IOS','ANDROID') NOT NULL,
    `last_seen_at` datetime(6) NOT NULL,
    `revoked_at` datetime(6) DEFAULT NULL,
    `created_at` datetime(6) NOT NULL,
    `updated_at` datetime(6) NOT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_push_tokens_user_id_token` (`user_id`, `token`),
    KEY `idx_push_tokens_user_id_revoked_at` (`user_id`, `revoked_at`),
    KEY `idx_push_tokens_token` (`token`),
    CONSTRAINT `fk_push_tokens_user_id` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
