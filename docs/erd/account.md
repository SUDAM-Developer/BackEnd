# ERD — 계정

> 공통 규칙 · 테이블 목록 · 관계도: [README](./README.md)

## 1. 계정 도메인

로그인은 카카오만 지원하고 카카오 회원번호(provider_id)로 사용자를 찾아요. 비밀번호는 저장하지 않아요.

### users (회원)

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `id` | BIGINT UNSIGNED | PK |  |
| `role` | ENUM(‘TEACHER’,‘PARENT’,‘STUDENT’) | NOT NULL | 웹 버전은 가입하면 TEACHER로 자동 저장 (역할 선택 1.1.2는 P1) |
| `is_admin` | BOOLEAN | NOT NULL, DEFAULT FALSE | 수담 운영자. 관리자 입금 승인(11.5.4) API 권한. 값은 DB에서 직접 켬 |
| `email` | VARCHAR(255) | NULL, UNIQUE | 카카오가 제공할 때만 저장. 탈퇴 시 NULL |
| `provider` | ENUM(‘KAKAO’) | NOT NULL |  |
| `provider_id` | VARCHAR(255) | NULL | 카카오 회원번호. 탈퇴 시 NULL |
| `created_at / updated_at` | DATETIME | NOT NULL |  |
| `withdrawn_at` | DATETIME | NULL | 논리 삭제. 카카오 연결 끊기도 함께 처리 (1.2.3) |
- 제약: UNIQUE(provider, provider_id). 앱 검증: 활성 계정이면 provider_id 필수.

### terms (이용 약관)

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `id` | BIGINT UNSIGNED | PK |  |
| `code` | VARCHAR(20) | NOT NULL | SERVICE / PRIVACY / CONTACT |
| `version` | SMALLINT UNSIGNED | NOT NULL | 1부터. 내용이 바뀌면 새 행 |
| `title` | VARCHAR(100) | NOT NULL |  |
| `is_required` | BOOLEAN | NOT NULL | [필수] 표시 |
| `target_role` | ENUM(‘TEACHER’,‘PARENT’,‘STUDENT’) | NULL | NULL = 전체 |
| `effective_at` | DATETIME | NOT NULL | 시행 시각. 시행 후 미동의 사용자는 재동의 화면 |
- 제약: UNIQUE(code, version).

### user_terms_agreements (회원 약관 동의)

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `id` | BIGINT UNSIGNED | PK |  |
| `user_id` | BIGINT UNSIGNED | FK → users |  |
| `terms_id` | BIGINT UNSIGNED | FK → terms | 버전별 행을 가리킴 |
| `agreed_at` | DATETIME | NOT NULL | 동의 일시 (1.1.3) |
| `withdrawn_at` | DATETIME | NULL | 선택 약관 철회 |
- 제약: UNIQUE(user_id, terms_id).

### teacher_profiles (선생님 프로필)

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `user_id` | BIGINT UNSIGNED | PK, FK → users | 1:1 |
| `name` | VARCHAR(10) | NOT NULL | 2~10자. 결제 입금자명 기본값 (11.5.1) |
| `subjects` | JSON | NOT NULL | 담당 과목 복수 선택 (1.1.4). 과목 코드 배열 `["ENGLISH","MATH"]` |
| `subject_other` | VARCHAR(20) | NULL | subjects에 OTHER가 있을 때 직접 입력한 과목명 |
| `onboarding_stage` | ENUM(‘PREPARING’,‘TEACHING’) | NULL | 가입 마지막 단계 선택 (1.1.5). 첫 과외 준비 / 이미 과외 중. NULL = 아직 고르지 않음(`/users/me` status `STAGE_REQUIRED`) |
| `first_tutoring_created_at` | DATETIME | NULL | 처음 과외를 만든 시각. 탭 잠금 해제 기준 (11.1.2). 과외를 모두 종료 · 삭제해도 지우지 않음. 구현: V2 마이그레이션(`datetime(6)`)으로 추가하고 기존 선생님은 가장 이른 과외 생성 시각(삭제 포함)으로 채움, 첫 과외 생성 때 비어 있을 때만 기록 |
| `intro_unlocked_at` | DATETIME | NULL | 소개서 전문 열림 = 묶음 결제 승인 시각 (11.5.4) |
| `prep_card_hidden_at` | DATETIME | NULL | 준비 카드 ✕ 시각 (11.1.1). 4/4 완료 전에는 숨길 수 없음(앱 검증) |
| `created_at / updated_at` | DATETIME | NOT NULL |  |
- 탭 잠금(11.1.2) = onboarding_stage = PREPARING AND first_tutoring_created_at IS NULL. 서버가 판단해 내려줘요.
- 구현 메모 (#127, V10): onboarding_stage · prep_card_hidden_at을 더했어요. 단계 선택 전 가입자를 위해 NULL을 허용하고, 기존 프로필은 TEACHING으로 채웠어요(갑자기 잠기지 않게). 잠금은 `TeacherProfile.isTabsLocked()`, API는 [docs/api/onboarding.md](../api/onboarding.md).
- 소개서 상태(1.2.5) = 전문 열림(intro_unlocked_at 있음) / 승인 대기(묶음 결제 요청 PENDING) / 진단만 봄(teacher_intros.diagnosed_at 있음 — 입력만 저장한 행은 진단 전) / 없음. 저장하지 않고 계산해요.
- 과목 코드는 테이블 없이 애플리케이션 enum(ENGLISH 영어 · MATH 수학 · KOREAN 국어 · SCIENCE 과학 · SOCIAL 사회 · OTHER 기타)으로 두고, 각 테이블에 코드 문자열로 저장해요. 기타 과목은 각 테이블의 subject_other에 직접 입력해요.

