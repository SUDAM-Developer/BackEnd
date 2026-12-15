-- 상담 학생 정보 (#139, 11.3.1 T-26). 첫 과외 준비 ② '학생 정보 넣기'. 커리큘럼 초안의 재료다.
-- 상담 메모는 학부모 · 학생에게 공개하지 않는다. 카톡 캡처는 글자만 읽어 메모에 넣고 이미지는 저장하지 않는다.
CREATE TABLE `consult_students` (
    `id` bigint NOT NULL AUTO_INCREMENT,
    `teacher_id` bigint NOT NULL,
    -- 1~10자 (필수, 앱 검증). 삭제할 때 NULL로 비운다.
    `student_name` varchar(10) DEFAULT NULL,
    -- tutorings와 같은 규칙: 6~12 = 초6~고3, 0 = 기타
    `grade_level` tinyint NOT NULL,
    `grade_other` varchar(20) DEFAULT NULL,
    `grade_school_year` smallint NOT NULL,
    `subject` varchar(20) NOT NULL,
    `subject_other` varchar(20) DEFAULT NULL,
    `current_level` enum('TOP','UPPER_MIDDLE','MIDDLE','LOWER','OTHER') NOT NULL,
    `current_level_other` varchar(20) DEFAULT NULL,
    `goal` enum('SCHOOL_EXAM','SUNEUNG','ADVANCE','BASICS','OTHER') NOT NULL,
    `goal_other` varchar(20) DEFAULT NULL,
    `upcoming_exam` varchar(50) DEFAULT NULL,
    -- 기간 칩(1개월 · 3개월 · 6개월 · 1년) 또는 기타 입력값, 계산용 주 수
    `period_label` varchar(20) NOT NULL,
    `period_weeks` tinyint NOT NULL,
    -- 수업 횟수 칩(주 1~3회) 또는 기타 입력값, 계산용 주 n회
    `frequency_label` varchar(20) NOT NULL,
    `lessons_per_week` tinyint NOT NULL,
    `consult_memo` text DEFAULT NULL,
    -- 11.4.3으로 과외를 만들면 연결한다 (커리큘럼 작업). 연결 뒤에는 수정할 수 없다.
    `tutoring_id` bigint DEFAULT NULL,
    `created_at` datetime(6) NOT NULL,
    `updated_at` datetime(6) NOT NULL,
    `deleted_at` datetime(6) DEFAULT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_consult_students_tutoring_id` (`tutoring_id`),
    KEY `idx_consult_students_teacher_id` (`teacher_id`),
    CONSTRAINT `fk_consult_students_teacher_id` FOREIGN KEY (`teacher_id`) REFERENCES `teacher_profiles` (`user_id`),
    CONSTRAINT `fk_consult_students_tutoring_id` FOREIGN KEY (`tutoring_id`) REFERENCES `tutorings` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
