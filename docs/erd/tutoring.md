# ERD — 과외

> 공통 규칙 · 테이블 목록 · 관계도: [README](./README.md)

## 3. 과외 도메인

과외 1개 = 학생 1명. 수업료 · 정산 회차 · 선불/후불 · 휴강 규칙은 사이클 기준 이력(tutoring_policies)으로 저장해요. 수업 일정은 적용 기간이 있는 반복 규칙이에요.

### tutorings (과외)

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `id` | BIGINT UNSIGNED | PK |  |
| `teacher_id` | BIGINT UNSIGNED | FK → teacher_profiles |  |
| `subjects` | JSON | NOT NULL | 과목 복수 선택 (T-05). 과목 코드 배열 `["ENGLISH","MATH"]`, 1개 이상 |
| `subject_other` | VARCHAR(10) | NULL | 과목 ‘기타’ 1~10자. subjects에 OTHER가 있을 때만 |
| `student_name` | VARCHAR(10) | NULL | 1~10자. 삭제 시 NULL |
| `grade_level` | TINYINT UNSIGNED | NOT NULL | 1~12 = 초1~고3 (화면 선택지는 초6~고3), 0 = 기타. 현재 학년 = grade_level + (올해 학년도 − grade_school_year), 12에서 멈춤. 1~8 또는 0(기타, 초1~5를 여기에 입력)이면 자녀 동의 필요 |
| `grade_other` | VARCHAR(10) | NULL | 학년 ‘기타’ 직접 입력 (예: 재수생, 성인) |
| `grade_school_year` | SMALLINT UNSIGNED | NOT NULL | 학년 기준 학년도 (3~12월은 그해, 1~2월은 전년도) |
| `status` | ENUM(‘ACTIVE’,‘ENDED’) | NOT NULL | 진행 중 / 종료 |
| `ended_at` | DATETIME | NULL | 수업 종료 (7.1.2) |
| `created_at / updated_at` | DATETIME | NOT NULL |  |
| `deleted_at` | DATETIME | NULL | 논리 삭제 |
- 제약: INDEX(teacher_id, status). 앱 검증: subjects에 OTHER가 있을 때만 subject_other 필수, grade_level = 0이면 grade_other 필수.
- 구독 판단(1.2.2): ‘수업 중’ 과외 수 = status = ACTIVE이고 deleted_at IS NULL인 행 수. 1개 이상인데 구독이 ‘이용 중’ 또는 ‘입금 대기(유예)’가 아니면 새 과외를 만들 수 없어요. 구독이 만료돼도 기존 과외의 기록 · 정산 · 학부모 링크는 그대로예요.
- 구현 메모 (팀 결정, 위 표보다 우선): `teacher_id`는 `TeacherProfile` 연관관계(`@ManyToOne(LAZY)`)예요. `teacher_profiles`의 PK가 `users.id`라 값은 그대로 `users.id`예요. 과목은 `teacher_profiles.subjects`와 같은 방식으로 `subjects` JSON 컬럼에 `Subject` enum 이름 배열을 저장해요(별도 테이블 없음 — 과목으로 검색하지 않고, 과외 목록 조회에 추가 쿼리가 생기지 않아요). 프로필과 같은 enum(`com.sudam.domain.user.enums.Subject`)을 써요. 화면 표시 이름('영어 · 수학', OTHER는 `subject_other`)은 `Tutoring.subjectNames()`로 만들어요. 예전 단일 컬럼 `subject` · 임시 컬럼 `subject_id`는 쓰지 않아요.
- 회원 탈퇴(#174): 선생님의 모든 과외를 `Tutoring.delete`로 논리 삭제하고 student_name을 NULL로 파기해요. 회차 기록 · 진도는 행째 지우고 리포트 코멘트(AI 초안 원본 · 부드럽게 바꾼 문장 포함) · 일정 메모는 NULL로 비워요. 회차 · 사이클 · 청구 · 리포트 숫자 · 공유 기록은 과외 행을 FK로 가리키고 개인을 알아볼 글이 없어 남겨요(물리 삭제하면 FK 순서가 10단계가 넘고 결제 이력까지 지워져요). 구현은 `WithdrawalDataPurger`, 동작 목록은 [docs/api/user.md](../api/user.md) '회원 탈퇴'.
- 데이터 마이그레이션 (#174, V15 `purge_withdrawn_teacher_data`): 이 수정 전에 탈퇴한 선생님(users.withdrawn_at IS NOT NULL)의 데이터를 같은 범위로 SQL로 정리해요 — 학부모 구독 revoked_at, 진도 · 기록 삭제, 리포트 코멘트 · AI 초안 NULL, 일정 논리 삭제 + 메모 NULL, 참여자 phone · link_token NULL + removed_at, 과외 student_name NULL + deleted_at. 조건에 이미 정리된 행을 빼서 다시 돌려도 같아요(멱등). 스키마는 바꾸지 않아요. 검증은 `WithdrawnTeacherDataMigrationTest`(Flyway 대상 14로 묶고 SQL을 테스트 트랜잭션에서 직접 실행).
- 공통 구현 메모 (과외 · 참여자 도메인): UNSIGNED는 붙이지 않았어요(`users`와 같음). ENUM 컬럼은 `@Enumerated(STRING)`이라 Hibernate가 MySQL ENUM으로 만들어요.

### tutoring_schedules (수업 일정)

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `id` | BIGINT UNSIGNED | PK |  |
| `tutoring_id` | BIGINT UNSIGNED | FK → tutorings |  |
| `day_of_week` | TINYINT UNSIGNED | NOT NULL | 1(월)~7(일) |
| `start_time / end_time` | TIME | NOT NULL | 10분 단위, 하루 안에서만 |
| `effective_from` | DATE | NOT NULL | 적용 시작일 (과외 생성일 또는 변경일) |
| `effective_to` | DATE | NULL | 적용 종료일. NULL = 현재 적용 중 |
| `created_at` | DATETIME | NOT NULL |  |
- 제약: INDEX(tutoring_id, effective_to). 요일을 바꾸면 기존 행의 effective_to를 채우고 새 행을 추가해요(요일 변경은 P1).
- 앱 검증: start_time < end_time, 같은 과외 · 같은 요일의 적용 기간이 겹치지 않음. P0에서 일정 없는 과외는 만들 수 없어요 (2.2.1, 요일 1개 이상 필수). 첫 수업 = 저장일 이후 첫 수업 요일.

### textbooks (교재)

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `id` | BIGINT UNSIGNED | PK |  |
| `tutoring_id` | BIGINT UNSIGNED | FK → tutorings |  |
| `name` | VARCHAR(20) | NOT NULL | 교재명 |
| `progress_unit` | ENUM(‘UNIT’,‘SECTION’,‘CHAPTER’,‘PAGE’,‘ROUND’,‘CUSTOM’) | NOT NULL | Unit / 단원 / Chapter / 페이지 / 회 / 기타 |
| `custom_unit_label` | VARCHAR(5) | NULL | CUSTOM일 때 단위 이름 1~5자 (예: 강, 과, 세트) |
| `start_position` | SMALLINT UNSIGNED | NOT NULL, DEFAULT 0 | 지금 진도. 비우면 0이고 첫 기록 제안 칩은 1부터 (2.1.2) |
| `ended_at` | DATETIME | NULL | 사용 종료 (P1) |
| `created_at` | DATETIME | NOT NULL |  |
- 앱 검증: 과외당 1~5권. 진도는 모든 단위(기타 포함)에서 숫자 범위로 저장하고 ’단위 + 숫자’로 표시 (2.1.2, 4.1.2). 교재 내용 · 목차는 저장하지 않음(저작권).

### tutoring_policies (과외 정책 이력)

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `id` | BIGINT UNSIGNED | PK |  |
| `tutoring_id` | BIGINT UNSIGNED | FK → tutorings |  |
| `effective_cycle_no` | INT UNSIGNED | NOT NULL | 적용 시작 사이클 번호 |
| `settlement_session_cnt` | TINYINT UNSIGNED | NOT NULL | 정산 회차 1~20 (2.2.2 · 2.2.4 화면 기준) |
| `payment_timing` | ENUM(‘PREPAID’,‘POSTPAID’) | NOT NULL | 선불 / 후불 |
| `tuition_fee` | INT UNSIGNED | NOT NULL | 정산 단위(사이클) 1번의 수업료 10,000~10,000,000원 |
| `same_day_cancel_recognized` | BOOLEAN | NOT NULL, DEFAULT FALSE | 학생 당일 취소 인정 여부 |
| `bank_code` | CHAR(3) | NULL | 은행 코드 (금융결제원 3자리). ’기타’면 NULL |
| `bank_name` | VARCHAR(20) | NOT NULL | 은행 이름. 목록 이름 또는 ‘기타’ 직접 입력 1~20자 (예: 증권사 CMA) |
| `account_number` | VARCHAR(255) | NOT NULL | 계좌번호 암호문. 원문은 숫자 10~14자리 (하이픈 입력 허용, 저장은 숫자만) |
| `account_last4` | CHAR(4) | NOT NULL | 계좌번호 뒤 4자리. ‘국민 ****1492 한서윤’ 표시용 |
| `account_holder` | VARCHAR(20) | NOT NULL | 예금주 1~20자 (기본값: 선생님 이름) |
| `created_at` | DATETIME | NOT NULL |  |
- 제약: INDEX(tutoring_id, effective_cycle_no, id).
- 사이클 N의 정책 = effective_cycle_no ≤ N인 행 중 가장 최근 것 (같으면 id가 큰 행). 구현: 레포지토리로 과외의 정책 목록을 읽고 순수 함수 `TutoringPolicies.applicableTo(policies, N)`으로 골라요. 해당 행이 없으면 빈 값.
- 구현 메모: `same_day_cancel_recognized`는 컬럼만 두고 P0에서는 항상 false로 생성해요(팀 결정). `bank_code`는 은행 목록에 없는 이름이면 NULL, `bank_name`에 입력값을 그대로 둬요. 이름 → 코드 변환은 API 작업에서 해요.
- 수정(2.5.1): P0는 수업료만, 다음 사이클부터. 다음 사이클에 적용될 예정 행이 이미 있으면 새 행을 만들지 않고 그 행을 덮어써요 (‘예정 이력 1줄’). 정산 회차 · 선불/후불 · 당일 취소 규칙 · 계좌 수정은 P1.
- 구현 메모 (#129): `POST /tutorings/{id}/policies`가 진행 중 사이클 + 1의 예정 행을 만들거나(`TutoringPolicy.scheduleFrom`, 계좌 포함 복사) 덮어써요(`changeScheduledFee`, 적용 전 예정 행만). 과외 행을 잠가 정산 실행과 순서를 맞춰요. 학생 상세의 `scheduledPolicy` · `policyHistory`가 이 행을 보여 줘요.
- 은행 목록(2.2.4): 국민 004 · 신한 088 · 우리 020 · 하나 081 · 농협 011 · 기업 003 · SC제일 023 · 씨티 027 · 카카오뱅크 090 · 토스뱅크 092 · 케이뱅크 089 · iM뱅크(대구) 031 · 부산 032 · 경남 039 · 광주 034 · 전북 037 · 제주 035 · 수협 007 · 산업 002 · 새마을금고 045 · 신협 048 · 우체국 071 · 저축은행 050 · 산림조합 064 · 기타(NULL).
- 계좌번호 전체는 선생님 본인, 학부모 교육비 화면([계좌 복사]), 정산 리포트의 교육비 안내(학부모가 보고 입금, #108 리뷰 결정)에 내려줘요. 목록 · 학생 상세는 뒤 4자리만. 실제 청구에 쓴 계좌는 invoices에 복사해요.

### tutoring_settings (공유 설정)

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `tutoring_id` | BIGINT UNSIGNED | PK, FK → tutorings | 1:1 |
| `preset_type` | ENUM(‘THOROUGH’,‘SIMPLE’,‘MINIMAL’) | NULL | 프리셋 유형 꼼꼼형 · 간단형 · 최소형 (2.3.1, 서버 · 프론트 같은 판정). [건너뛰기]는 SIMPLE |
| `parent_update_frequency` | ENUM(‘EVERY_SESSION’,‘AT_SETTLEMENT’,‘NONE’) | NOT NULL | 학부모 근황: 매 수업 후 / 정산 때만 / 보내지 않음 |
| `homework_notify_enabled` | BOOLEAN | NOT NULL | 학생 숙제 알림 켜기 · 끄기. 받는 사람은 학생만 (2.3.2). 학생 번호가 없으면 켜지 않음 |
| `unpaid_reminder_enabled` | BOOLEAN | NOT NULL, DEFAULT FALSE | 미입금 알림 (전날 9시, 선생님께, 6.3.2) |
| `updated_at` | DATETIME | NOT NULL |  |
- 기록 항목 · 학부모 공개 항목 설정은 P2(4.2.5)예요. P0는 아래 고정값을 써요.
- P0 고정값 (2.3.2): 이해도 필수 · 태도 없음. 근황에는 이해도 · 지난 숙제 · 다음 숙제를 공개하고, 관찰 한 줄은 선생님이 쓴 문장 그대로 근황 ‘선생님 한 줄’에 공개(근황 카톡 메시지 설명에 담아요. 따로 회차 화면은 없어요). 정산 리포트에서는 관찰 메모 원문을 학부모에게 보여주지 않아요(6.2.2).

