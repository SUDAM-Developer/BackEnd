# ERD — 첫 과외 준비

> 공통 규칙 · 테이블 목록 · 관계도: [README](./README.md)

## 2. 첫 과외 준비 도메인

소개서 → 학생 정보 → 커리큘럼 → 과외 등록 4단계(11.0.0)를 맡아요. 준비 카드의 단계별 완료는 저장하지 않고 아래처럼 계산해요 (11.1.1 완료 조건).

| 단계 | 완료 조건 |
| --- | --- |
| ① 소개서 만들기 | teacher_intros.diagnosed_at IS NOT NULL (무료 진단 완료) 또는 teacher_profiles.intro_unlocked_at IS NOT NULL (소개서 전문 승인) |
| ② 학생 정보 넣기 | 삭제되지 않은 consult_students 행 1개 이상 (학생 정보를 저장함) |
| ③ 커리큘럼 받기 | curricula.generated_at IS NOT NULL인 행 1개 이상 (커리큘럼을 받음) |
| ④ 과외 만들기 | curricula.tutoring_id IS NOT NULL인 행 1개 이상 (커리큘럼으로 만든 과외 저장) |

② · ③은 명세 문구가 '커리큘럼을 받음' · '[이 커리큘럼으로 과외 만들기]를 누름'이지만, 학생 정보를 저장해도 막힌 것처럼 보여서 기획 확인(2026-12-24) 뒤 위 기준으로 바꿨어요 (#213). ①은 명세 문구가 '전문 승인'이지만 HI-FI T-29('저장O / 입금안함' 1/4)를 따라 진단만 마쳐도 완료예요 (#209).

구현 메모 (#127, #149): 계산은 `OnboardingService`(GET /api/v1/onboarding)가 해요. ③은 `generated_at`이 있는(한 번이라도 생성에 성공한) 커리큘럼으로 판단해요 — 처음 생성이 실패한 행(FAILED, 단계 없음)은 '받음'이 아니에요. ④는 #151에서 위 조건대로 채웠어요.

### teacher_intros (소개서)

`UT 이후`

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `id` | BIGINT UNSIGNED | PK |  |
| `teacher_id` | BIGINT UNSIGNED | NOT NULL, UNIQUE, FK → teacher_profiles | 선생님당 1개. 다시 만들면 칸 내용을 덮어씀 |
| `school_major` | VARCHAR(24) | NOT NULL | 학교 · 전공 1~24자 (공백만이면 빈 값) |
| `inputs` | JSON | NOT NULL | 칩 입력 6그룹. {“currentStatus”:{code, other}, “targetLevels”:[{code, other}…], “fitStudents”:[{code, other}…], “experience”:{…}, “strengths”:[{code, other}…], “style”:{…}}. 각 그룹 끝 [기타]는 other 1~20자. #231 전에 저장한 행은 단일 값 “targetLevel” · “fitStudent”이고, 읽을 때 하나짜리 목록으로 바꿔요 |
| `achievement_line` | VARCHAR(80) | NULL | 성과 · 내 경험 한 줄 (선택) |
| `length_mode` | ENUM(‘SHORT’,‘NORMAL’) | NOT NULL, DEFAULT ‘NORMAL’ | 짧게 · 핵심 5칸 / 보통 · 8칸 (11.2.4) |
| `ai_status` | ENUM(‘PENDING’,‘DONE’,‘FAILED’) | NULL | 생성 중 / 완료 / 실패(입력값 유지 + [다시 시도]) |
| `diagnosed_at` | DATETIME | NULL | 처음 생성 성공 시각 = 무료 진단 완료 (11.2.3) |
| `generated_at` | DATETIME | NULL | 마지막 생성 시각 |
| `copied_at` | DATETIME | NULL | 마지막 [복사하기] 시각. 준비 카드 완료 조건에서는 빠짐 |
| `created_at / updated_at` | DATETIME | NOT NULL |  |
- 입력 코드: currentStatus = ENROLLED · ON_LEAVE · GRADUATED, targetLevels(1개 이상) = ELEMENTARY · MIDDLE · HIGH, fitStudents(1~3개) = BASICS · LOWER_TO_MIDDLE · TOP_KEEP · SCHOOL_EXAM · SUNEUNG, experience = NONE · MENTORING · ACADEMY_ASSISTANT · ACADEMY_TEACHER, strengths(1~2개) = GRADES · EASY_EXPLAIN · EXAM_ANALYSIS · HOMEWORK_CARE · DIAGNOSIS · OWN_STRUGGLE, style = CONCEPT · PROBLEM · SCHOOL_EXAM · SUNEUNG. 모든 그룹에 OTHER(기타). 강점에서는 기타도 2개 중 1개로 셈.
- 과목 · 이름은 프로필 값을 써요. 인공지능에는 연락처 · 실명을 보내지 않아요.

### teacher_intro_input_drafts (소개서 입력 임시 저장)

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `id` | BIGINT UNSIGNED | PK |  |
| `teacher_id` | BIGINT UNSIGNED | NOT NULL, UNIQUE, FK → teacher_profiles | 선생님당 1개. 다시 임시 저장하면 덮어씀 |
| `inputs` | JSON | NOT NULL | 쓰다 만 입력. {schoolMajor, 칩 6그룹, achievementLine}. 고르지 않은 칸은 null, [기타]의 other는 비어 있을 수 있음 |
| `created_at / updated_at` | DATETIME | NOT NULL |  |
- 필수 7개를 다 채우기 전에는 teacher_intros에 넣을 수 없어(NOT NULL) 따로 둬요. 입력을 정식으로 저장하거나 탈퇴하면 행을 지워요 (#207, V16).

### teacher_intro_sections (소개서 칸)

`UT 이후`

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `id` | BIGINT UNSIGNED | PK |  |
| `intro_id` | BIGINT UNSIGNED | NOT NULL, FK → teacher_intros |  |
| `section_key` | ENUM(‘HEADLINE’,‘ABOUT’,‘STYLE’,‘FIT’,‘CURRICULUM’,‘CARE’,‘PROOF’,‘GUIDE’) | NOT NULL | 8칸: 한 줄 소개 · 선생님 소개 · 수업 방식 · 잘 맞는 학생 · 커리큘럼 · 교재 · 관리 방식 · 성과 · 내 경험 · 수업 안내 · 상담 |
| `sort_order` | TINYINT UNSIGNED | NOT NULL | 1~8 |
| `body` | TEXT | NOT NULL | 지금 본문 (선생님이 고치면 바뀜) |
| `is_ai_draft` | BOOLEAN | NOT NULL, DEFAULT TRUE | ‘AI 초안’ 배지. [고치기] → [완료]하면 FALSE |
| `fill_status` | ENUM(‘FILLED’,‘SUDAM_FILLS’,‘BETTER_IF_WRITTEN’) | NOT NULL | 진단 배지: 채움 / 수담이 채워요 / 쓰면 더 좋아요 (11.2.2 규칙) |
| `updated_at` | DATETIME | NOT NULL |  |
- 제약: UNIQUE(intro_id, section_key).
- 결제 승인 전(intro_unlocked_at NULL)에는 관리 방식(CARE) 칸 본문만 내려주고 나머지 7칸 본문은 응답에 넣지 않아요 (11.2.3 ‘블러 칸 실제 본문은 클라이언트로 보내지 않음’). 관리 방식 칸이 없으면 첫 칸을 공개해요.
- 짧게(SHORT) = HEADLINE · ABOUT · STYLE · CARE · GUIDE 5칸.
- 칸별 사용 비율(%)과 인기 선생님 소개서 건수 N은 설정값이에요. 칸별 사용 비율은 근거 있는 통계가 없어 비워 두었어요 (#230).
- 구현 메모 (#115, V7): `com.sudam.domain.intro`. 두 테이블과 입력 저장 · 조회 · 칸 고치기 · 길이 · 복사 API를 만들었어요. `ai_status` · `diagnosed_at` · `generated_at`과 칸 만들기는 AI 생성 작업이 채워요. teacher_intro_sections에는 공통 규칙대로 `created_at`도 있어요. 설정값은 `sudam.intro.*`(reference-count · typical-length · usage-percent)예요. 탈퇴하면 칸 → 소개서 순으로 지워요. API는 [docs/api/intro.md](../api/intro.md).

### consult_students (상담 학생 정보)

`UT 이후`

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `id` | BIGINT UNSIGNED | PK |  |
| `teacher_id` | BIGINT UNSIGNED | NOT NULL, FK → teacher_profiles |  |
| `student_name` | VARCHAR(10) | NULL | 1~10자 (필수, 앱 검증). 삭제 시 NULL |
| `grade_level` | TINYINT UNSIGNED | NOT NULL | tutorings와 같은 규칙. 6~12 = 초6~고3, 0 = 기타 |
| `grade_other` | VARCHAR(20) | NULL | 학년 ‘기타’ 직접 입력 |
| `grade_school_year` | SMALLINT UNSIGNED | NOT NULL | 학년 기준 학년도 |
| `subject` | VARCHAR(20) | NOT NULL | 과목 코드 (ENGLISH … OTHER) |
| `subject_other` | VARCHAR(20) | NULL | 과목 ‘기타’ (11.3.1은 20자) |
| `current_level` | ENUM(‘TOP’,‘UPPER_MIDDLE’,‘MIDDLE’,‘LOWER’,‘OTHER’) | NOT NULL | 지금 성적 4단계 + 기타 (상위권 · 중상위권 · 중위권 · 하위권) |
| `current_level_other` | VARCHAR(20) | NULL |  |
| `goals` | JSON | NOT NULL | 고른 순서의 목표 [{code, other}…] 1개 이상 (#231, V20). code = SCHOOL_EXAM 내신 대비 · SUNEUNG 수능 대비 · ADVANCE 선행 · BASICS 기초 다지기 · OTHER 기타(other 1~20자). V20이 옛 goal · goal_other를 하나짜리 목록으로 옮겼어요 |
| `upcoming_exam` | VARCHAR(50) | NULL | 다가오는 시험 (선택) |
| `period_label` | VARCHAR(20) | NOT NULL | 기간 칩(1개월 · 3개월 · 6개월 · 1년) 또는 기타 입력 |
| `period_weeks` | TINYINT UNSIGNED | NOT NULL | 계산용 주 수. 1개월 4 · 3개월 12 · 6개월 24 · 1년 48. 기타는 숫자를 읽어 계산(‘2개월’ → 8), 못 읽으면 12 |
| `frequency_label` | VARCHAR(20) | NOT NULL | 수업 횟수 칩(주 1~3회) 또는 기타 입력 |
| `lessons_per_week` | TINYINT UNSIGNED | NOT NULL | 계산용 주 n회. 기타는 숫자를 읽음(‘주 4회’ → 4), 못 읽으면 2 |
| `consult_memo` | TEXT | NULL | 상담 메모. 학부모 · 학생에게 공개하지 않음 |
| `tutoring_id` | BIGINT UNSIGNED | NULL, UNIQUE, FK → tutorings | 11.4.3으로 과외를 등록하거나 기존 과외에 확정하면(7.2.3) 연결 |
| `target_tutoring_id` | BIGINT UNSIGNED | NULL, FK → tutorings | 이미 과외 중인 학생용이면 그 과외 (7.2.3, V17). 확정 전 단계의 행은 과외 하나에 하나만 둠 (서비스가 프로필을 잠그고 확인, CONSULT409_3) |
| `created_at / updated_at` | DATETIME | NOT NULL |  |
| `deleted_at` | DATETIME | NULL | 논리 삭제 |
- 앱 검증: 필수 7개(이름 · 학년 · 과목 · 성적 · 목표 · 기간 · 횟수). 칩 그룹 6개의 [기타]는 입력칸이 채워져야 선택으로 봐요. subject = OTHER일 때만 subject_other 필수.
- 카톡 캡처(11.3.1)는 글자만 읽어 consult_memo에 넣고 이미지는 저장하지 않아요.
- 구현 메모 (#139, V11): 엔티티 `com.sudam.domain.consult.entity.ConsultStudent`. 저장 · 조회 · 수정 API는 [docs/api/consult.md](../api/consult.md)예요. 칩 코드는 저장하지 않고 period_label · frequency_label에서 되돌려요(칩 이름이 아니면 기타). 기타 기간 · 횟수 계산은 `ConsultPlanCalculator`(1~96주 · 주 1~7회 밖이면 기본값). 정수 열은 다른 테이블처럼 부호 있는 tinyint · smallint예요. 준비 카드 ②의 `target.consultStudentId`는 마지막 상담 학생이에요. 탈퇴하면 행을 지워요(커리큘럼을 먼저 지움, #149). 삭제(deleted_at) API는 아직 없어요.

### curricula (커리큘럼)

`UT 이후`

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `id` | BIGINT UNSIGNED | PK |  |
| `teacher_id` | BIGINT UNSIGNED | NOT NULL, FK → teacher_profiles |  |
| `consult_student_id` | BIGINT UNSIGNED | NULL, UNIQUE, FK → consult_students | 상담 학생 1명당 커리큘럼 1개. 같은 학생 [다시 만들기]는 덮어씀 (이용권 추가 차감 없음) |
| `tutoring_id` | BIGINT UNSIGNED | NULL, UNIQUE, FK → tutorings | 이미 과외 중인 학생(7.2.3)이거나 11.4.3 등록 후 |
| `pass_id` | BIGINT UNSIGNED | NULL, UNIQUE, FK → curriculum_passes | 처음 생성할 때 쓴 이용권 (11.5.3) |
| `goal` | VARCHAR(100) | NULL | 목표 한 줄 |
| `total_weeks / lessons_per_week / minutes_per_lesson` | TINYINT UNSIGNED / TINYINT UNSIGNED / SMALLINT UNSIGNED | NOT NULL | 상담 학생 정보에서 계산 (한 번 90분 기본). 총 회차 = 주 수 × 주 n회 |
| `lesson_structure` | JSON | NULL | 한 번 수업 구성 [{“part”:“숙제 확인”,“minutes”:10}, …] |
| `suggestion` | JSON | NULL | 과외 만들기 미리 채움: 요일 · 시간(18:00–19:30) · 정산 회차(min(8, 주 n회 × 4)) · 선불 · 수업료 예시 |
| `memo_reflections` | JSON | NULL | 상담 메모 반영 문구 목록 (✓ 목록) |
| `ai_status` | ENUM(‘PENDING’,‘DONE’,‘FAILED’) | NULL |  |
| `is_ai_draft` | BOOLEAN | NOT NULL, DEFAULT TRUE | ‘AI 초안’ 표시. 선생님이 고치면 FALSE |
| `handed_off_at` | DATETIME | NULL | [이 커리큘럼으로 과외 만들기]를 누른 시각 (준비 카드 ④에서 과외 만들기 다시 시작) |
| `plan_token` | VARCHAR(64) | NULL, UNIQUE | 수업 계획서 링크 토큰. 폐기하면 NULL |
| `plan_token_issued_at` | DATETIME | NULL |  |
| `plan_shared_at` | DATETIME | NULL | 마지막 공유 시각. updated_at이 더 늦으면 ‘선생님이 계획을 수정했어요’ (9.2.5) |
| `created_at / updated_at` | DATETIME | NOT NULL |  |
| `deleted_at` | DATETIME | NULL | 논리 삭제. plan_token도 NULL |
- 앱 검증: consult_student_id와 tutoring_id 중 하나 이상. 과외를 만든 뒤(tutoring_id 있음)에는 읽기 전용 (11.4.2, 수정은 P1).
- 구현 메모 (#149, V12): 엔티티 `com.sudam.domain.curriculum.entity.Curriculum`. API는 [docs/api/curriculum.md](../api/curriculum.md).
  - 이번에는 상담 학생에서만 만들어 `consult_student_id`는 NOT NULL이에요. 이미 과외 중인 학생용도 상담 학생을 거쳐요 (#211, 아래).
  - 표에 없는 열 2개를 더했어요: `generated_at`(처음 생성 성공 시각, 준비 카드 ③ 기준이고 없으면 화면에 보이지 않음), `content_updated_at`(선생님이 고친 시각, 계획서 '수정했어요'용 — `updated_at`은 연결 · 넘기기에도 바뀌어 오탐해요).
  - **과외를 만든 뒤에도 고칠 수 있어요**(데모 기준, 사용자 결정 12-16). 다시 만들기만 막아요(CURRICULUM409_2).
  - 생성은 소개서와 같은 구조예요: 상담 학생 잠금 → PENDING → 트랜잭션 밖 AI 호출 → 커리큘럼 잠금 후 저장. 처음이면 같은 트랜잭션에서 프로필을 잠그고 이용권을 써요. 2분 지난 PENDING은 멈춘 생성으로 봐요.
  - 다시 만들면 단계 · 교재를 sort_order 기준으로 제자리에서 덮어써요. 그래서 curriculum_stages · curriculum_textbooks에 UNIQUE(curriculum_id, sort_order)를 뒀어요.
  - 진도 단위는 tutoring의 `ProgressUnit`을 같이 써요. boolean은 다른 테이블처럼 bit(1)이에요.
- 구현 메모 (#153): 수업 계획서는 과외에 연결된 학부모 링크(L-07 `GET /links/{token}`의 plan)로만 보여요. 상담 단계 계획서 링크는 디자인 · 데모에 없어 `plan_token` · `plan_token_issued_at` · `plan_shared_at`은 아직 쓰지 않아요(NULL). 수정 표시는 `content_updated_at`이 과외 생성 시각과 `handed_off_at` 중 나중보다 늦을 때예요.
- 구현 메모 (#211, V17): 이미 과외 중인 학생(7.2.3)은 `consult_students.target_tutoring_id`에 어느 과외용인지 남기고, `POST /curricula/{id}/tutoring-link`로 확정하면 `tutoring_id`를 채워요. 확정 전에는 학부모 계획서에 보이지 않아요.
- 구현 메모 (#151): [이 커리큘럼으로 과외 만들기]가 `handed_off_at`(처음 한 번), 과외 저장(`POST /tutorings`의 curriculumId)이 `curricula.tutoring_id` · `consult_students.tutoring_id`를 채워요. 준비 카드 ④ = tutoring_id 있음, handed_off_at만 있으면 ④가 과외 만들기를 다시 시작해요. 학생 상세 카드는 `findByTutoringId`.
- 수업 계획서 토큰을 참여자 링크와 따로 둔 이유는 상담 단계에서는 학부모가 아직 참여자가 아니기 때문이에요(9.2.5, 11.4.4). 계획서 화면에는 교육비 · 연락처 · 상담 메모를 넣지 않아요.

### curriculum_stages (커리큘럼 단계)

`UT 이후`

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `id` | BIGINT UNSIGNED | PK |  |
| `curriculum_id` | BIGINT UNSIGNED | NOT NULL, FK → curricula |  |
| `sort_order` | TINYINT UNSIGNED | NOT NULL | 1부터 |
| `weeks` | TINYINT UNSIGNED | NOT NULL | 단계 길이(주). 4단계 비율 17% · 40% · 25% · 나머지 (11.4.1) |
| `period_label` | VARCHAR(20) | NOT NULL | 기간 (예: 1~2주) |
| `name` | VARCHAR(30) | NOT NULL | 단계 이름 (예: 진단과 개념) |
| `content` | VARCHAR(200) | NOT NULL | 단계 내용 ([고치기] 대상) |
| `progress_text` | VARCHAR(50) | NULL | 교재 · 진도 (예: 개념원리 1~3단원) |
- 제약: INDEX(curriculum_id, sort_order). P0는 4단계 고정, 단계 추가 · 삭제는 P1 (11.4.2). 내용을 모두 지우면 이전 내용 유지(앱 검증).

### curriculum_textbooks (커리큘럼 교재)

`UT 이후`

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `id` | BIGINT UNSIGNED | PK |  |
| `curriculum_id` | BIGINT UNSIGNED | NOT NULL, FK → curricula |  |
| `name` | VARCHAR(20) | NOT NULL | 교재명 |
| `role` | ENUM(‘MAIN_CANDIDATE’,‘SUB’) | NOT NULL | 주교재 후보(AI 추천 2개) / 부교재 |
| `is_selected` | BOOLEAN | NOT NULL, DEFAULT FALSE | 고른 주교재 (후보 중 1개만, 앱 검증) |
| `progress_unit` | ENUM(‘UNIT’,‘SECTION’,‘CHAPTER’,‘PAGE’,‘ROUND’,‘CUSTOM’) | NOT NULL | 영어는 UNIT, 그 외 SECTION(단원) |
| `custom_unit_label` | VARCHAR(5) | NULL |  |
| `sort_order` | TINYINT UNSIGNED | NOT NULL |  |
- 11.4.3으로 과외를 등록하면 고른 주교재를 textbooks로 넘기고 시작 진도 = 1이에요. 교재 DB에 없는 과목은 ‘OO 기본서 / 문제집 / 실전서’. 교재 내용 · 목차는 저장하지 않아요(저작권).

