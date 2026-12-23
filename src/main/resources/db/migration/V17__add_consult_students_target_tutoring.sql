-- 이미 과외 중인 학생의 커리큘럼 (#211, 7.2.3). 상담 학생이 '어느 과외용인지'를 남긴다.
-- tutoring_id는 커리큘럼을 확정 연결한 과외(유일)이고, 이 열은 확정 전 단계라 과외 하나에 여러 행이 있을 수 있다.
ALTER TABLE `consult_students`
    ADD COLUMN `target_tutoring_id` bigint DEFAULT NULL AFTER `tutoring_id`,
    ADD KEY `idx_consult_students_target_tutoring_id` (`target_tutoring_id`),
    ADD CONSTRAINT `fk_consult_students_target_tutoring_id` FOREIGN KEY (`target_tutoring_id`) REFERENCES `tutorings` (`id`);
