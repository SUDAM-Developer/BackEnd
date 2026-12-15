# ERD — 결제

> 공통 규칙 · 테이블 목록 · 관계도: [README](./README.md)

## 9. 결제 도메인

`UT 이후` — 계좌이체 + 수담 수동 승인, PG 없음

| 상품 | 가격 (설정값, 예시) | 승인하면 |
| --- | --- | --- |
| BUNDLE 묶음: 소개서 전문 + 커리큘럼 | 12,900원 | teacher_profiles.intro_unlocked_at + 커리큘럼 이용권 1개 |
| CURRICULUM_PASS 커리큘럼 이용권 | 9,900원 | 커리큘럼 이용권 1개 |
| SUBSCRIPTION 구독 (학생 2명부터) | 월 4,900원 | 첫 승인은 subscriptions 생성(시작일 = 승인일), 이후 승인은 결제일 1개월 연장 |

[입금했어요]를 눌러도 아무것도 열리지 않고, 관리자가 승인해야 열려요. 소개서 진단 · 미리보기와 학생 1명 기록 · 정산은 무료예요.

승인 도구 (11.5.4): 운영자(users.is_admin)는 관리자 API(목록 · 승인 · 반려)와 단순한 관리자 페이지로 처리하고, 새 요청과 24시간 넘은 요청은 슬랙으로 알림을 받아요. 승인 · 반려는 서비스 한 곳에서 한 트랜잭션으로 처리해요(상태 변경 · 소개서 열기 · 이용권 지급 · 구독 생성 · 연장 · 처리자 기록 · 선생님 푸시). DB를 직접 고치지 않아요.

구현 메모 (#111, V5): `com.sudam.domain.payment`. payment_requests · curriculum_passes · subscriptions와 teacher_profiles.intro_unlocked_at을 만들었어요. payment_requests의 tutoring_draft_id는 V6(#113), consult_student_id는 V12(#149)에서 ALTER로 더했어요(둘 다 ON DELETE SET NULL, 엔티티에는 ID만). pending_key는 DB 생성 열이라 엔티티에 매핑하지 않아요. 승인 · 반려는 조건부 UPDATE 대신 행 잠금(findByIdForUpdate) 후 엔티티 메서드가 PENDING을 확인해요(같은 효과). 슬랙 알림 · admin_alerted_at 채우기 · 다음 달 안내 작업은 아직 없어요. API는 [docs/api/payment.md](../api/payment.md).

### payment_requests (결제 요청)

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `id` | BIGINT UNSIGNED | PK |  |
| `teacher_id` | BIGINT UNSIGNED | NOT NULL, FK → teacher_profiles |  |
| `product` | ENUM(‘BUNDLE’,‘CURRICULUM_PASS’,‘SUBSCRIPTION’) | NOT NULL |  |
| `amount` | INT UNSIGNED | NOT NULL | 요청 시점 가격 스냅샷 |
| `depositor_name` | VARCHAR(10) | NOT NULL | 입금자명 = 선생님 이름 (11.5.1) |
| `status` | ENUM(‘PENDING’,‘APPROVED’,‘REJECTED’) | NOT NULL | 승인 대기 / 승인 / 확인 못 함 |
| `pending_key` | VARCHAR(20) | 생성 컬럼 | IF(status = ‘PENDING’, product, NULL) STORED |
| `consult_student_id` | BIGINT UNSIGNED | NULL, FK → consult_students | 커리큘럼 진입(11.3.1)에서 온 결제. 승인 후 [커리큘럼 받기]가 이 학생으로 바로 생성 |
| `tutoring_draft_id` | BIGINT UNSIGNED | NULL, FK → tutoring_drafts | 구독 요청 때 저장한 과외 (1.2.2) |
| `requested_at` | DATETIME | NOT NULL | [입금했어요] 시각 |
| `processed_at` | DATETIME | NULL | 승인 · 반려 시각 |
| `processed_by` | BIGINT UNSIGNED | NULL, FK → users | 처리한 운영자 (is_admin) |
| `reject_reason` | VARCHAR(200) | NULL | 반려 사유 (선택) |
| `admin_alerted_at` | DATETIME | NULL | 24시간 넘은 승인 대기 관리자 알림 1회 (11.5.4) |
| `created_at / updated_at` | DATETIME | NOT NULL |  |
- 제약: UNIQUE(teacher_id, pending_key) — 같은 상품 승인 대기는 1건 (11.5.1 ‘두 번 누름 · 같은 상품 승인 대기 중 다시 누름 → 새 요청을 만들지 않음’). INDEX(status, requested_at).
- 승인 · 반려는 status = ‘PENDING’일 때만 바꿔요 (UPDATE … WHERE id = ? AND status = ’PENDING’, 영향 0이면 이미 처리됨). 중복 승인 방지 (11.5.4).
- 반려 뒤 다시 [입금했어요]는 새 행이에요 (이력 유지). 설정 ‘입금 내역’(1.2.5)은 이 테이블 최신순.

### curriculum_passes (커리큘럼 이용권)

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `id` | BIGINT UNSIGNED | PK |  |
| `teacher_id` | BIGINT UNSIGNED | NOT NULL, FK → teacher_profiles |  |
| `payment_request_id` | BIGINT UNSIGNED | NOT NULL, UNIQUE, FK → payment_requests | 묶음 또는 이용권 결제 1건당 1개 |
| `expires_at` | DATETIME | NOT NULL | 승인일 + 1개월. 연장하면 + 1개월 |
| `extension_count` | TINYINT UNSIGNED | NOT NULL, DEFAULT 0 | 0 또는 1 |
| `extended_at` | DATETIME | NULL |  |
| `used_at` | DATETIME | NULL | 커리큘럼 생성 성공 시각. 값이 있으면 ‘사용함’ |
| `used_student_name` | VARCHAR(10) | NULL | ‘사용함 · 학생 이름’ 표시용 스냅샷 (학생 삭제 시 NULL) |
| `created_at` | DATETIME | NOT NULL |  |
- 상태는 계산: 사용함 = used_at 있음, 만료 = used_at NULL이고 expires_at ≤ 지금, 사용 가능 = 나머지. 명세의 ’서버 스케줄러’는 만료 표시를 위한 것이라 조회 시 계산으로 같은 결과를 내요. 사용한 커리큘럼은 curricula.pass_id로 찾아요.
- 연장 (1.2.5): 사용 가능 · extension_count = 0일 때만. 만료 후에는 불가.
- 사용 (11.3.1 · 11.5.3): 사용 가능한 것 중 expires_at이 가장 이른 것부터. 커리큘럼 생성이 성공한 트랜잭션에서만 used_at을 채워요(실패하면 차감 없음). 같은 학생 [다시 만들기]는 차감 없음. 구현(#149)은 `CurriculumPass.use` · 프로필 행 잠금 뒤 `findFirst…OrderByExpiresAtAscIdAsc`예요.

### subscriptions (구독)

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `id` | BIGINT UNSIGNED | PK |  |
| `teacher_id` | BIGINT UNSIGNED | NOT NULL, UNIQUE, FK → teacher_profiles | 선생님당 1행 |
| `status` | ENUM(‘ACTIVE’,‘ENDED’) | NOT NULL | 이용 중 / 종료 |
| `started_on` | DATE | NOT NULL | 시작일 = 첫 승인일 |
| `next_billing_on` | DATE | NOT NULL | 다음 결제일. 첫 승인일 + 1개월, 이후 아래 연장 규칙 |
| `ended_at` | DATETIME | NULL | 문의로 해지한 시각 (P0는 해지 버튼 없음) |
| `created_at / updated_at` | DATETIME | NOT NULL |  |
- 제약: INDEX(status, next_billing_on) — 매일 안내 작업이 결제일이 가까운 구독을 찾을 때 써요.
- 상태는 저장하지 않고 계산해요 (유예 일수는 설정값 7일).

| 화면 상태 | 조건 |
| --- | --- |
| 이용 중 | ACTIVE이고 오늘 < next_billing_on |
| 입금 대기 (유예) | ACTIVE이고 next_billing_on ≤ 오늘 < next_billing_on + 유예 일수 |
| 만료 | ACTIVE이고 오늘 ≥ next_billing_on + 유예 일수, 또는 ENDED |
| 없음 (학생 1명 무료) | 행 없음 |
| 승인 대기 | 위 상태와 함께 SUBSCRIPTION 결제 요청이 PENDING (배너 문구만 바뀜) |
- 다음 달 결제 (1.2.2): 매일 09:00 작업이 결제일 3일 전 · 당일인 ACTIVE 구독 중 승인 대기 요청이 없는 것에 선생님 푸시(SUBSCRIPTION_DUE · SUBSCRIPTION_OVERDUE) + 앱 배너. 중복은 notification_jobs.idempotency_key = 구독 id + next_billing_on + 종류로 막아요. 선생님은 계좌이체 후 [입금했어요] → 결제 요청(SUBSCRIPTION) → 관리자 승인.
- 연장 규칙 (승인할 때): 결제일 전이나 유예 기간 안에 입금했으면 next_billing_on + 1개월(미리 내면 쌓임). 만료 뒤 입금이면 next_billing_on = 승인일 + 1개월, started_on은 유지. ENDED였다면 ACTIVE로 되돌려요.
- ENDED는 문의로 해지한 경우만이에요. 입금하지 않아 만료된 건 status를 바꾸지 않고 계산으로 판단해요.
- 만료되면 새 과외 만들기만 막아요. 과외를 종료해 수업 중 과외가 1개 이하가 돼도 구독은 유지 (1.2.2). 결제 요청 이력은 payment_requests(product = SUBSCRIPTION).

### tutoring_drafts (과외 임시 저장)

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `id` | BIGINT UNSIGNED | PK |  |
| `teacher_id` | BIGINT UNSIGNED | NOT NULL, FK → teacher_profiles |  |
| `payload` | JSON | NOT NULL | 과외 만들기 입력값 전체 (POST /tutorings 요청 본문과 같은 구조) |
| `student_name` | VARCHAR(10) | NULL | 카드 ‘OO 과외 · 저장해 둔 정보’ 표시용 |
| `status` | ENUM(‘SAVED’,‘USED’) | NOT NULL | 저장됨 / 사용됨 |
| `saved_key` | TINYINT | 생성 컬럼 | IF(status = ‘SAVED’, 1, NULL) STORED |
| `used_at` | DATETIME | NULL | [이어서 만들기] 후 과외 생성 시각 |
| `used_tutoring_id` | BIGINT UNSIGNED | NULL, FK → tutorings |  |
| `created_at / updated_at` | DATETIME | NOT NULL | 저장 시각 |
- 제약: UNIQUE(teacher_id, saved_key) — 임시 저장은 1건만 (1.2.2). 다시 저장하면 그 행의 payload를 덮어써요.
- 카드 상태(7.1.1)는 계산: 승인 대기(연결된 구독 결제 요청 PENDING) / 승인 · 이어서 만들기 / 입금 확인 못 함(가장 최근 요청 REJECTED, [다시 입금했어요]).
- 구현 메모 (#113, V6): 엔티티는 `com.sudam.domain.tutoring.entity.TutoringDraft`(payload는 `TutoringCreateRequest` JSON). saved_key는 DB 생성 열이라 매핑하지 않아요. payment_requests.tutoring_draft_id는 V6에서 ALTER로 더했고 FK ON DELETE SET NULL이에요(탈퇴로 저장본을 지워도 결제 이력은 남음). 카드 상태는 연결된 요청 대신 '구독 이용 중 · 유예 / 구독 요청 승인 대기 / 가장 최근 구독 요청 반려'로 계산해요 — [다시 입금했어요]가 일반 `POST /payment-requests`로 새 요청을 만들어도 같은 카드가 따라가게.
- 연락처(학부모 · 학생 번호)가 들어 있어 탈퇴(1.2.3) 때 행을 지워요. 저장본 지우기 버튼은 명세에 아직 없어요(7.1.1 비고).

