-- 휴강 (#91): 휴강 사유와 휴강 처리 시각.
ALTER TABLE sessions
    ADD COLUMN cancel_reason enum('HOLIDAY','STUDENT_ADVANCE','STUDENT_SAME_DAY','TEACHER') NULL,
    ADD COLUMN canceled_at datetime(6) NULL;
