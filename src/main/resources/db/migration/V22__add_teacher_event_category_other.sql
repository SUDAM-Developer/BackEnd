-- 선생님 일정 종류 '기타'의 직접 입력 칸 (#236). 메모와 따로 저장한다.
-- 지금까지 '기타' 내용은 메모에 함께 저장돼 메모와 구분할 수 없으므로 옮기지 않는다.
ALTER TABLE `teacher_events`
    ADD COLUMN `category_other` varchar(20) NULL AFTER `category`;
