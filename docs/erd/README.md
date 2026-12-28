# ERD

> 최종 수정: 2026-12-09
> 작성 규칙은 `.claude/rules/jpa-convention.md`를 따른다.

- 기준: SUDAM 기능명세서 11-01 ver, 결제 방식 10/31 최종 정리. 괄호 속 숫자(예: 2.2.4)는 기능명세서 번호
- 규모: 9개 도메인, 41개 테이블 (UT 전 22 · UT 이후 18 · P2 1)

## 도메인별 파일

| 파일 | 도메인 |
| --- | --- |
| [`account.md`](./account.md) | 1. 계정 |
| [`prep.md`](./prep.md) | 2. 첫 과외 준비 |
| [`tutoring.md`](./tutoring.md) | 3. 과외 |
| [`participant.md`](./participant.md) | 4. 참여자 |
| [`session.md`](./session.md) | 5. 수업 |
| [`record.md`](./record.md) | 6. 기록 |
| [`settlement.md`](./settlement.md) | 7. 정산 |
| [`notification.md`](./notification.md) | 8. 알림 |
| [`payment.md`](./payment.md) | 9. 결제 |

## 공통 규칙

- DB: MySQL 8.x. CHECK 제약은 쓰지 않고 ’앱 검증’은 서비스 · 요청 객체 검증에서 확인
- PK: BIGINT UNSIGNED AUTO_INCREMENT (코드 테이블은 SMALLINT)
- 시각: DATETIME에 한국 시간 저장. JDBC serverTimezone=Asia/Seoul, JVM 기본 타임존, MySQL time_zone = ’+09:00’을 함께 맞춤
- 문자셋: utf8mb4
- 삭제: 논리 삭제(withdrawn_at, deleted_at, removed_at) + 개인정보 · 식별값은 NULL로 파기
- 계산으로 구할 수 있는 상태(읽음, 무응답, 미기록, 회차 번호, 기간, 준비 카드 단계 완료, 이용권 만료, 구독 이용 중 · 입금 대기 · 만료 · 승인 대기, 소개서 상태)는 저장하지 않음
- 계좌번호는 애플리케이션에서 암호화해 저장 (JPA 변환기, 컬럼 길이 255). 화면에 쓰는 뒤 4자리는 따로 저장해 목록에서 복호화하지 않음
  - 구현: `com.sudam.global.crypto.AccountNumberConverter` (AES-256-GCM, 저장값 = Base64(IV 12바이트 + 암호문 + 태그)). 키는 `.env`의 `ACCOUNT_ENCRYPTION_KEY`(Base64 32바이트). 매번 새 IV라 같은 계좌번호도 암호문이 달라요
- 토큰(링크 · 수업 계획서 · 캘린더 구독)은 SecureRandom 32바이트를 URL 안전 문자열로 저장. 재발급은 새 값, 폐기는 NULL 또는 revoked_at
- ‘조건에 맞는 행은 1개만’ 규칙은 생성 컬럼 + 유일 제약으로 DB에서 보장 (cycles.in_progress_key, invoices.active_cycle_key, payment_requests.pending_key, tutoring_drafts.saved_key, calendar_subscriptions.active_key)
  - 현재 미구현: 마이그레이션 도구(Flyway)는 도입했지만 생성 컬럼은 아직 추가하지 않았어요. 별도 이슈에서 추가하기 전까지는 서비스에서 보장해요
- 실제 스키마는 Flyway 마이그레이션(`src/main/resources/db/migration`)이 만들어요. 엔티티를 바꾸면 마이그레이션과 이 문서를 함께 고쳐요
- 설정값(DB에 두지 않음): 결제 가격, 수담 입금 계좌, 인기 선생님 소개서 건수 · 칸별 사용 비율(통계가 없어 비움), 수업료 예시 단가(회당 45,000원), 구독 유예 일수(7일), 구독 안내 시점(결제일 3일 전). 결제 요청에는 그때 금액을 복사해 둠
- 소개서는 선생님당 1개(다시 만들면 덮어씀). 인기 선생님 사례 데이터는 서비스 DB에 넣지 않음

## 테이블 목록

| 도메인 | 테이블 | 개발 시점 |
| --- | --- | --- |
| 계정 | users, terms, user_terms_agreements, teacher_profiles | UT 전 |
| 첫 과외 준비 | teacher_intros, teacher_intro_input_drafts, teacher_intro_sections, consult_students, curricula, curriculum_stages, curriculum_textbooks | UT 이후 |
| 과외 | tutorings, tutoring_schedules, textbooks, tutoring_policies, tutoring_settings | UT 전 |
| 참여자 | participants | UT 전 |
| 수업 | cycles, sessions, makeup_requests | UT 전 |
| 수업 | teacher_events, session_time_changes, calendar_subscriptions | UT 이후 |
| 수업 | parent_requests | P2 |
| 기록 | session_records, session_progress | UT 전 |
| 기록 | session_record_revisions | UT 이후 |
| 정산 | settlement_reports, settlement_report_progress, settlement_report_views, invoices, invoice_amount_adjustments, invoice_payments | UT 전 |
| 알림 | link_shares | UT 전 |
| 알림 | notification_jobs, notification_attempts, push_tokens | UT 이후 |
| 결제 | payment_requests, curriculum_passes, subscriptions, tutoring_drafts | UT 이후 |

## 관계도

```mermaid
erDiagram
    users ||--o{ user_terms_agreements : "user_id"
    terms ||--o{ user_terms_agreements : "terms_id"
    users ||--o| teacher_profiles : "user_id"
    teacher_profiles ||--o| teacher_intros : "teacher_id"
    teacher_profiles ||--o| teacher_intro_input_drafts : "teacher_id"
    teacher_intros ||--o{ teacher_intro_sections : "intro_id"
    teacher_profiles ||--o{ consult_students : "teacher_id"
    tutorings ||--o| consult_students : "tutoring_id"
    teacher_profiles ||--o{ curricula : "teacher_id"
    consult_students ||--o| curricula : "consult_student_id"
    tutorings ||--o| curricula : "tutoring_id"
    curriculum_passes ||--o| curricula : "pass_id"
    curricula ||--o{ curriculum_stages : "curriculum_id"
    curricula ||--o{ curriculum_textbooks : "curriculum_id"
    teacher_profiles ||--o{ tutorings : "teacher_id"
    tutorings ||--o{ tutoring_schedules : "tutoring_id"
    tutorings ||--o{ textbooks : "tutoring_id"
    tutorings ||--o{ tutoring_policies : "tutoring_id"
    tutorings ||--o| tutoring_settings : "tutoring_id"
    users ||--o{ participants : "user_id"
    tutorings ||--o{ participants : "tutoring_id"
    participants ||--o{ participants : "guardian_consent_by"
    tutorings ||--o{ cycles : "tutoring_id"
    tutorings ||--o{ sessions : "tutoring_id"
    cycles ||--o{ sessions : "cycle_id"
    tutoring_schedules ||--o{ sessions : "schedule_id"
    sessions ||--o| makeup_requests : "canceled_session_id"
    participants ||--o{ makeup_requests : "selected_by"
    sessions ||--o| makeup_requests : "makeup_session_id"
    tutorings ||--o{ session_time_changes : "tutoring_id"
    tutoring_schedules ||--o{ session_time_changes : "schedule_id"
    sessions ||--o{ session_time_changes : "session_id"
    teacher_profiles ||--o{ teacher_events : "teacher_id"
    tutorings ||--o{ teacher_events : "tutoring_id"
    teacher_profiles ||--o{ calendar_subscriptions : "teacher_id"
    participants ||--o{ calendar_subscriptions : "participant_id"
    curricula ||--o{ calendar_subscriptions : "curriculum_id"
    tutorings ||--o{ parent_requests : "tutoring_id"
    participants ||--o{ parent_requests : "requester_id"
    sessions ||--o{ parent_requests : "target_session_id"
    makeup_requests ||--o{ parent_requests : "makeup_request_id"
    sessions ||--o| session_records : "session_id"
    sessions ||--o{ session_progress : "session_id"
    textbooks ||--o{ session_progress : "textbook_id"
    session_records ||--o{ session_record_revisions : "session_record_id"
    tutorings ||--o{ settlement_reports : "tutoring_id"
    cycles ||--o| settlement_reports : "cycle_id"
    settlement_reports ||--o{ settlement_report_progress : "report_id"
    textbooks ||--o{ settlement_report_progress : "textbook_id"
    settlement_reports ||--o{ settlement_report_views : "report_id"
    participants ||--o{ settlement_report_views : "participant_id"
    tutorings ||--o{ invoices : "tutoring_id"
    cycles ||--o{ invoices : "billed_cycle_id"
    settlement_reports ||--o{ invoices : "report_id"
    tutoring_policies ||--o{ invoices : "policy_id"
    participants ||--o{ invoices : "confirm_requested_by"
    invoices ||--o{ invoice_amount_adjustments : "invoice_id"
    invoices ||--o{ invoice_payments : "invoice_id"
    teacher_profiles ||--o{ link_shares : "teacher_id"
    tutorings ||--o{ link_shares : "tutoring_id"
    participants ||--o{ link_shares : "participant_id"
    teacher_profiles ||--o{ notification_jobs : "teacher_id"
    tutorings ||--o{ notification_jobs : "tutoring_id"
    notification_jobs ||--o{ notification_attempts : "job_id"
    push_tokens ||--o{ notification_attempts : "push_token_id"
    users ||--o{ push_tokens : "user_id"
    teacher_profiles ||--o{ payment_requests : "teacher_id"
    users ||--o{ payment_requests : "processed_by"
    consult_students ||--o{ payment_requests : "consult_student_id"
    tutoring_drafts ||--o{ payment_requests : "tutoring_draft_id"
    payment_requests ||--o| curriculum_passes : "payment_request_id"
    teacher_profiles ||--o{ curriculum_passes : "teacher_id"
    teacher_profiles ||--o| subscriptions : "teacher_id"
    teacher_profiles ||--o{ tutoring_drafts : "teacher_id"
    tutorings ||--o| tutoring_drafts : "used_tutoring_id"
```

## 레디스

| 데이터 | 키 예시 | 유효 시간 | 비고 |
| --- | --- | --- | --- |
| 리프레시 토큰 | rt:{userId} | 로그인 유지 기간(14일) | 값은 RT 원문. 회원당 1개라 로그인 · 재발급 때 덮어씀. 로그아웃 · 탈퇴 · 재사용 감지 시 삭제 |
| 액세스 토큰 차단 목록 | bl:{jti} | 토큰의 남은 만료 시간(최대 30분) | 로그아웃 · 탈퇴 시 등록. 키 존재 여부만 보고 값은 'logout'. 만료로 자동 정리 |
| 멱등 응답 | idem:{userId}:{Idempotency-Key(소문자)} | 처리 중 2분 / 완료 24시간 | 두 번 실행되면 안 되는 POST의 첫 응답 저장. 같은 키면 저장된 응답 반환. 첫 요청 처리 중엔 2분짜리 처리 중 표시(SET NX, 요청별 토큰 포함 — 처리 최대 시간보다 길어야 함), 2xx만 저장하고 4xx면 키 삭제, 5xx면 처리 중 표시를 남겨 2분 만료. 완료 · 삭제는 값이 아직 그 요청의 예약일 때만(Lua). 회차 기록처럼 대상이 하나로 정해지는 저장은 DB 유일 제약으로 막음 |
| 없는 링크 요청 제한 | link-miss:{ip} | 1분 | 없는 토큰으로 들어온 횟수. 분당 20회를 넘으면 잠시 차단 |

## 데모데이 이후 · P2에 더할 것

- 학부모 자동 알림 (P1): push_tokens.participant_id, notification_jobs의 받는 사람 구분, 예약 발송 워커, 발송 시간 08:00~21:00 (8.1.4)
- 공지 (5.3.2, P1): 공지 테이블 신규 (tutoring_id, 내용 500자, 받는 사람, 작성 시각)
- 설정 수정 P1 (2.5.1): 정산 회차 · 선불/후불 · 당일 취소 규칙 · 계좌 · 교재 · 요일 변경, ‘이번 사이클부터’ 적용
- 근황 주 1회(WEEKLY) (P1): tutoring_settings.parent_update_frequency에 다시 추가
- 학부모 요청 (5.3.1, P2): parent_requests의 [다른 날짜 제안] 대상 컬럼 이름은 도입 때 정함
- 기록 항목 · 공개 항목 설정, 사용자 정의 항목 (4.2.5, P2): 이해도 · 태도 사용 여부, 선택지 이름, 학부모 공개 여부를 tutoring_settings에 이때 다시 설계
- 카드 결제(PG) · 자동 결제, 입금 자동 확인(6.3.3), 수입 정리(6.4.1): 이번 범위 밖
