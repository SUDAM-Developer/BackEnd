# ERD — 정산

> 공통 규칙 · 테이블 목록 · 관계도: [README](./README.md)

## 7. 정산 도메인

정산 기록은 cycles, 리포트는 settlement_reports, 교육비 청구는 invoices가 맡아요. 리포트 통계는 정산 회차를 채운 기록 저장 순간에 만들어지고 발송 후 고정돼요.

### settlement_reports (정산 리포트)

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `id` | BIGINT UNSIGNED | PK |  |
| `tutoring_id` | BIGINT UNSIGNED | FK → tutorings |  |
| `cycle_id` | BIGINT UNSIGNED | UNIQUE, FK → cycles |  |
| `completed_count / target_count / canceled_count` | TINYINT UNSIGNED | NOT NULL | 진행 회차 / 정산 단위 / 휴강 수. 휴강 수는 이 사이클 기간 안의 CANCELED 행 수(날짜 범위로 계산) |
| `homework_rate / prev_homework_rate` | TINYINT UNSIGNED | NULL | 숙제 수행률 % / 직전 리포트 수행률 |
| `understanding_high / _medium / _low` | TINYINT UNSIGNED | NOT NULL | 이해도 상 · 중 · 하 횟수. 평균은 이 값으로 계산 |
| `comment` | TEXT | NULL | 발송될 코멘트 |
| `ai_draft_comment` | TEXT | NULL | 인공지능 초안 원본 |
| `ai_softened_sentences` | JSON | NULL | [{original, softened}]. 선생님만 봄 |
| `comment_source` | ENUM(‘AI_DRAFT’,‘AI_EDITED’,‘TEACHER’) | NULL | ‘AI 초안’ 배지 |
| `ai_status` | ENUM(‘PENDING’,‘DONE’,‘FAILED’,‘SKIPPED’) | NOT NULL, DEFAULT ‘PENDING’ | SKIPPED: 관찰 메모 0건 + 진도 없음이라 AI를 부르지 않음 |
| `ai_generated_at` | DATETIME | NULL | 마지막 초안 생성 시각. 사이클 기록의 updated_at이 더 늦으면 ‘기록이 바뀌었어요’ + [초안 다시 만들기] (4.3.2) |
| `comment_reviewed_at` | DATETIME | NULL | NULL이면 [카톡 보내기] 비활성 (6.2.3) |
| `status` | ENUM(‘GENERATED’,‘SCHEDULED’,‘SENT’,‘FAILED’) | NOT NULL, DEFAULT ‘GENERATED’ | SCHEDULED · FAILED는 데모데이 이후 예약 발송 |
| `scheduled_at` | DATETIME | NULL | 예약 발송 (P1) |
| `delivery_method` | ENUM(‘KAKAO_SHARE’,‘MANUAL’,‘SCHEDULED_PUSH’) | NULL |  |
| `sent_at` | DATETIME | NULL | 첫 전송 확인. 이후 내용 고정 |
| `created_at / updated_at` | DATETIME | NOT NULL |  |
- 제약: INDEX(tutoring_id, status), INDEX(status, scheduled_at).

### settlement_report_progress (리포트 진도 표)

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `id` | BIGINT UNSIGNED | PK |  |
| `report_id` | BIGINT UNSIGNED | FK → settlement_reports |  |
| `textbook_id` | BIGINT UNSIGNED | FK → textbooks |  |
| `textbook_name` | VARCHAR(20) | NOT NULL | 스냅샷 |
| `start_label` | VARCHAR(30) | NOT NULL | 이 사이클 첫 진도 |
| `end_label` | VARCHAR(30) | NOT NULL | 이 사이클 마지막 진도 |
| `textbook_status` | ENUM(‘ACTIVE’,‘ADDED’,‘ENDED’) | NOT NULL | 기간 중 추가 · 사용 종료 표기 |
| `sort_order` | TINYINT UNSIGNED | NOT NULL |  |
- 제약: UNIQUE(report_id, textbook_id).
- 발송 후 기록을 고쳐도 보낸 진도 표가 바뀌지 않게 고정해요.

정산 리포트 구현 메모 (#27, 위 표보다 우선)

- 지금 만든 컬럼은 요약 · 진도 표와 코멘트 · 발송 확인이에요. `settlement_reports`는 id · tutoring_id · cycle_id(UNIQUE) · 회차 수 3종 · 수행률 2종 · 이해도 3종 · status · comment · comment_source · comment_reviewed_at · delivery_method · sent_at · created_at / updated_at이에요. AI 컬럼(`ai_draft_comment` · `ai_softened_sentences` · `ai_status` · `ai_generated_at`)은 #146(V13)에서 추가했어요. `scheduled_at`과 INDEX(status, scheduled_at)는 예약 발송 기능과 함께 추가해요.
- 코멘트 · 발송 (#43, UT용): 선생님이 코멘트를 저장하면 comment_reviewed_at = 지금 (comment_source 규칙은 아래 #146). 발송 확인은 comment_reviewed_at이 있어야 하고 status = SENT, delivery_method = KAKAO_SHARE, sent_at = 지금(이미 SENT면 그대로). SENT 뒤에는 코멘트를 고칠 수 없어요. 코멘트 저장 · 발송 확인 · 기록 수정(#95)은 리포트 행을 잠근 뒤(SELECT … FOR UPDATE, 과외는 잠그지 않음) 바꿔서 서로 덮어쓰지 않아요. 발송 기록(link_shares)은 아직 만들지 않아요. UT 시드는 리포트에 AI 초안(comment_source = AI_DRAFT, 미확인)을 넣어요.
- AI 코멘트 초안 (#146, V13)
    - 생성: 리포트를 만들 때(`SettlementReportGenerator`) 관찰 메모 0건 + 진도 표 없음이면 ai_status = SKIPPED, 아니면 PENDING으로 두고 `SettlementReportCreatedEvent`를 발행해요. 기록 저장이 커밋된 뒤 `ReportCommentDraftListener`(AFTER_COMMIT + @Async)가 AI로 초안을 만들어요. 롤백되면 만들지 않아요.
    - 결과: 성공하면 comment = ai_draft_comment = 초안, comment_source = AI_DRAFT, comment_reviewed_at = NULL, ai_status = DONE, ai_softened_sentences · ai_generated_at을 채워요. 실패하면 FAILED. 생성 중 선생님이 코멘트를 먼저 저장했거나 보냈으면 결과를 버려요(PENDING인 채로 남음).
    - 멈춘 생성: 서버가 생성 도중 재시작되면 PENDING이 남아요. 조회 응답만 마지막 변경(updated_at)에서 1분이 지난 PENDING을 FAILED로 보여 주고 DB 값은 바꾸지 않아요.
    - [초안 다시 만들기](`POST .../comment/draft`): 시작할 때 상태를 바꾸지 않고, 성공하면 위 '결과'처럼 덮어써요(확인 해제). 실패하면 리포트 그대로.
    - comment_source: 저장한 글이 ai_draft_comment와 같으면 AI_DRAFT, 다르면 AI_EDITED, ai_draft_comment가 없으면 TEACHER.
    - 기록 수정(#95): 발송 전 리포트의 기록을 고치면 comment_reviewed_at = NULL(`resetReview`), 코멘트는 그대로예요. ‘기록이 바뀌었어요’는 사이클 인정 회차 기록의 MAX(updated_at) > ai_generated_at으로 조회 때 계산해요. 진도만 고쳐도 기록 수정이 session_records.updated_at을 갱신해요.
    - 시드 · 마이그레이션: 시드 초안은 ai_generated_at = NULL(‘기록이 바뀌었어요’ 비교 안 함). V13은 기존 행을 코멘트가 있으면 DONE, 없으면 FAILED로 채우고, comment_source = AI_DRAFT인 행은 ai_draft_comment에 comment를 복사해요.
- 통계는 정산 시점에 계산하고, 발송 전에 기록을 고치면 같은 계산으로 다시 계산해요(`SettlementReportGenerator.recalculate`). 다시 계산하는 건 숙제 수행률 · 이해도 3종 · 진도 표(지우고 다시 만듦)뿐이고, 회차 수 · 직전 수행률은 그대로예요. 발송 후에는 바꾸지 않아요.
  - `completed_count` · `canceled_count`: `CycleSessionReader.countRecognized` · `canceledIn` 크기 (정산 판단과 같은 기준).
  - `target_count`: 이 사이클 번호에 적용된 정책의 정산 회차.
  - `homework_rate`: 인정 회차 기록의 (DONE + PARTIAL × 0.5) ÷ 지난 숙제 결과가 있는 기록 수 × 100, 반올림. 결과가 없으면 NULL.
  - `prev_homework_rate`: 직전 사이클(cycle_no − 1) 리포트의 `homework_rate`를 복사. 없으면 NULL.
  - `understanding_*`: 인정 회차 기록의 이해도 개수.
- 진도 표: 인정 회차의 `session_progress`를 회차 정렬 순서로 읽어, 교재마다 첫 행의 start_position ~ 마지막 행의 end_position을 라벨로 저장해요. sort_order는 교재 ID 순(0부터), textbook_status는 교재 추가 · 종료 기능 전이라 항상 ACTIVE예요.
- 진도 라벨: UNIT `Unit 12`, CHAPTER `Chapter 3`, SECTION `3단원`, PAGE `45p`, ROUND `3회`, CUSTOM은 숫자 + custom_unit_label(`9강`).
- 사이클 기간은 컬럼에 두지 않고 조회 때 인정 회차 MIN ~ MAX(session_date)로 계산해요. 발송 기능에서 고정이 필요하면 컬럼으로 옮겨요.
- 휴강 사유: `sessions.cancel_reason` 컬럼이 아직 없어 `canceledIn`의 cancelReason은 NULL이에요 (휴강 기능과 함께 채움).

### settlement_report_views (리포트 열람)

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `report_id` | BIGINT UNSIGNED | PK, FK → settlement_reports |  |
| `participant_id` | BIGINT UNSIGNED | PK, FK → participants |  |
| `first_viewed_at` | DATETIME | NOT NULL | 첫 열람 시각. 행이 있으면 읽음 |
- 학부모 2명이면 한 명이라도 열면 읽음 (6.2.5).
- 구현 메모 (#45): 엔티티 `SettlementReportView`, 복합 키 `SettlementReportViewId`(`@EmbeddedId` + `@MapsId`). 리포트 목록의 `viewedAt`은 리포트별 MIN(first_viewed_at)이에요. 학부모 링크 API(`GET /api/v1/links/{token}/reports/{reportId}`, #47)가 처음 열 때 기록해요 (INSERT … ON DUPLICATE KEY UPDATE로 첫 시각 유지, 학부모만). 시드 리셋은 이 테이블을 `settlement_report_progress`보다 먼저 지워요.

### invoices (교육비 청구)

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `id` | BIGINT UNSIGNED | PK |  |
| `tutoring_id` | BIGINT UNSIGNED | FK → tutorings |  |
| `billed_cycle_id` | BIGINT UNSIGNED | NOT NULL, FK → cycles | 청구 대상 사이클 (선불은 다음 사이클) |
| `active_cycle_key` | BIGINT UNSIGNED | 생성 컬럼 | IF(status <> ‘CANCELED’, billed_cycle_id, NULL) STORED |
| `report_id` | BIGINT UNSIGNED | NULL, FK → settlement_reports | 함께 발송된 리포트. 선불 첫 청구 · 리포트 없는 종료는 NULL |
| `policy_id` | BIGINT UNSIGNED | FK → tutoring_policies | 적용한 정책 |
| `kind` | ENUM(‘FIRST’,‘NEXT’,‘CURRENT’,‘FINAL’) | NOT NULL | 수입 탭 이름: 첫 N회차(선불 첫 청구) / 다음 N회차(선불) / 이번 N회차(후불) / 마지막 정산 (6.1.2) |
| `payment_timing` | ENUM(‘PREPAID’,‘POSTPAID’) | NOT NULL | 스냅샷 |
| `tuition_fee / settlement_session_cnt` | INT UNSIGNED / TINYINT UNSIGNED | NOT NULL | 스냅샷 |
| `unit_price` | INT UNSIGNED | NOT NULL | 회당 단가 = 수업료 ÷ 정산 회차, 원 미만 버림 |
| `recognized_count` | TINYINT UNSIGNED | NULL | 후불 · 종료 청구의 인정 회차 |
| `calculated_amount` | INT UNSIGNED | NOT NULL | 자동 계산 금액 |
| `amount` | INT UNSIGNED | NOT NULL | 최종 청구 금액 (수정 반영) |
| `snapshot` | JSON | NOT NULL | 계산 근거: 인정 회차, 회당 단가, 휴강 내역, 적용 정책 (6.1.2) |
| `refundable_amount` | INT UNSIGNED | NULL | 선불 중도 종료 시 ‘직접 돌려 드릴’ 금액 (표시용, 7.1.2) |
| `bank_code / bank_name / account_number / account_last4 / account_holder` | CHAR(3) / VARCHAR(20) / VARCHAR(255) / CHAR(4) / VARCHAR(20) | NOT NULL (bank_code만 NULL) | 청구 시점 계좌 스냅샷 (정책에서 복사, 계좌번호는 암호문) |
| `status` | ENUM(‘PENDING’,‘CONFIRM_REQUESTED’,‘PARTIAL’,‘PAID’,‘CANCELED’) | NOT NULL | 입금 대기 / 확인 대기 / 일부 입금 / 입금 완료 / 취소 |
| `confirm_requested_by` | BIGINT UNSIGNED | NULL, FK → participants | [입금했어요]를 누른 학부모 |
| `confirm_requested_at` | DATETIME | NULL |  |
| `notified_at` | DATETIME | NULL | 교육비 안내를 처음 보낸 시각 (리포트 발송 확인 · 첫 교육비 안내 [보냈어요], #188). ‘이번 달’ 판단 기준 |
| `renotified_at` | DATETIME | NULL | [카톡으로 입금 안내 다시 보내기] 마지막 시각 (‘카톡으로 입금 안내를 다시 보냈어요’) |
| `reminder_sent_at` | DATETIME | NULL | 선생님 미입금 알림 1회 (6.3.2) |
| `canceled_at` | DATETIME | NULL | 취소 시각 |
| `created_at / updated_at` | DATETIME | NOT NULL |  |
- 제약: UNIQUE(active_cycle_key), INDEX(tutoring_id, status), INDEX(status, notified_at). 취소되지 않은 청구는 사이클당 1개이고, 취소 후 재발행할 수 있어요.
- 수업료가 필수라 정산하면 항상 교육비 청구가 생겨요(6.1.2의 ‘수업료 미입력’ 예외 없음).

### invoice_amount_adjustments (교육비 수정 이력)

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `id` | BIGINT UNSIGNED | PK |  |
| `invoice_id` | BIGINT UNSIGNED | FK → invoices |  |
| `before_amount` | INT UNSIGNED | NOT NULL |  |
| `after_amount` | INT UNSIGNED | NOT NULL |  |
| `reason` | VARCHAR(200) | NOT NULL | 사유 필수. 교육비 카드에 ’금액 수정 사유’로 표시 |
| `adjusted_by` | ENUM(‘TEACHER’,‘SYSTEM’) | NOT NULL, DEFAULT ‘TEACHER’ | SYSTEM = 수업 종료 때 선불 미입금 청구를 진행 회차만큼으로 자동 변경 (7.1.2) |
| `created_at` | DATETIME | NOT NULL |  |
- 금액 수정 (6.1.3): 함께 보낸 정산 리포트가 발송 완료(SENT)면 수정할 수 없어요.

### invoice_payments (입금 확인)

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `id` | BIGINT UNSIGNED | PK |  |
| `invoice_id` | BIGINT UNSIGNED | FK → invoices |  |
| `amount` | INT UNSIGNED | NOT NULL | 선생님이 확인한 금액. 일부 입금은 여러 행 |
| `confirmed_at` | DATETIME | NOT NULL | 수입 탭 월별 합계 기준 |
| `canceled_at` | DATETIME | NULL | 잘못 확인한 입금 되돌리기. 합계에서 제외 |

### 교육비 구현 메모 (팀 결정, 위 표보다 우선)

엔티티: `com.sudam.domain.invoice.entity`의 `Invoice` · `InvoiceAmountAdjustment` · `InvoicePayment`.

- `billed_cycle_id` · `report_id`는 cycles · settlement_reports 엔티티가 생기기 전이라 연관관계 없는 숫자 열이에요 (`Long billedCycleId` NOT NULL, `Long reportId` NULL, FK 없음). 컬럼 이름은 표 그대로라 연관관계로 바꿔도 스키마는 같아요.
- `tutoring_id` · `policy_id` · `confirm_requested_by`는 `@ManyToOne(LAZY)` 연관관계예요. 과외는 정책에서 가져와서 청구와 정책의 과외가 항상 같아요.
- `active_cycle_key` 생성 열과 UNIQUE(active_cycle_key)는 만들지 않았어요. P0에서는 정산 실행이 진행 중 사이클을 잠그고 청구를 만드는 것으로 '사이클당 취소되지 않은 청구 1개'를 보장해요.
- UNSIGNED는 붙이지 않았어요 (과외 · 참여자 도메인과 같음).
- 계좌 스냅샷 5개 컬럼은 `Invoice.issue`가 정책에서 복사해요. 계좌번호는 `AccountNumberConverter`로 다시 암호화돼서 정책 행과 암호문이 달라요.
- `snapshot`은 값 객체 `InvoiceSnapshot`을 `@JdbcTypeCode(SqlTypes.JSON)`으로 저장해요. 키는 아래 6개로 고정이고, 레코드 컴포넌트 이름이 곧 키라 바꾸지 않아요. 날짜는 `yyyy-MM-dd` 문자열이에요 (Hibernate가 Jackson 2 · 3 어느 쪽을 써도 같은 JSON).

| 키 | 타입 | 설명 |
| --- | --- | --- |
| `recognizedCount` | 숫자 \| null | 인정 회차. 정산한 사이클 기준. 정산 없이 만든 청구(선불 첫 청구 FIRST)는 null |
| `unitPrice` | 숫자 | 회당 단가 (수업료 ÷ 정산 회차, 원 미만 버림) |
| `settlementSessionCount` | 숫자 | 정산 회차 |
| `paymentTiming` | `PREPAID` \| `POSTPAID` | 선불 / 후불 |
| `cycleStartDate` | `yyyy-MM-dd` \| null | 사이클 시작일. 정산한 사이클 기준. 정산 없이 만든 청구(선불 첫 청구 FIRST)는 null |
| `canceledLessons` | 배열 | 휴강 내역. 각 항목 `date`(`yyyy-MM-dd`), `cancelReason`(sessions.cancel_reason의 enum 이름). 없으면 `[]` |

- 상태 변경은 엔티티 메서드로만 해요. 모두 `InvoiceRepository.findByIdForUpdate`로 청구 행을 잠근 뒤 호출해요.

| 메서드 | 동작 | 예외 |
| --- | --- | --- |
| `Invoice.issue(policy, billedCycleId, reportId, kind, amount, snapshot)` | 정책 · 계좌 복사, PENDING, calculated_amount = amount | |
| `recordPayment(amount, confirmedAt)` | amount NULL이면 잔액 전부, 잔액보다 크면 잔액까지만. 합계 ≥ amount면 PAID, 아니면 PARTIAL. confirm_requested_*는 남김 | 취소 `INVOICE409_1`, 완납 `INVOICE409_3` |
| `cancelPayment(payment, canceledAt)` | 입금 되돌리기. 합계로 상태 재계산 (확인 대기는 다 받은 경우가 아니면 유지) | 취소 `INVOICE409_1` |
| `requestConfirm(participant, requestedAt)` | PENDING · PARTIAL → CONFIRM_REQUESTED. 학부모 [입금했어요] API(#107)가 `findByIdForUpdate`로 잠근 뒤 호출 | 그 외 상태 `INVOICE409_5` |
| `rejectConfirm()` | 합계에 따라 PENDING · PARTIAL (다 받았으면 PAID), confirm_requested_* 비움. 확인 대기가 아니면 그대로 | 취소 `INVOICE409_1` |
| `adjustAmount(newAmount, reason, by)` | 같으면 그대로, 다르면 이력 행 + 상태 재계산 (확인 대기는 다 받은 경우가 아니면 유지) | 취소 `INVOICE409_1`, 입금 합계 미만 `INVOICE409_2` |
| `cancel(canceledAt)` | CANCELED | |

- 리포트가 발송 완료(SENT)면 금액을 바꿀 수 없다(`INVOICE409_4`)는 검사는 `adjustAmount`를 부르는 쪽(교육비 수정 API)이 해요. 리포트 엔티티가 이 도메인 밖이라서예요.
- 입금 · 수정 이력은 `Invoice`의 `@OneToMany(mappedBy, cascade = PERSIST)`로 묶여 있어 메서드가 만든 행은 따로 저장하지 않아도 flush 때 저장돼요.

### 처리 규칙

**정산 실행 (6.1.1)**: `com.sudam.domain.settlement.service.SettlementService.settleIfReached(tutoringId)` → `SettlementResult(settled, cycleId, reportId, invoiceId)`.

담당 · 호출 구조 (11/13 · 11/14 김강민 · 정홍준 합의)

1. 정산 실행은 정홍준 담당이에요. 기록 저장(김강민)이 저장 트랜잭션 안에서 `settleIfReached`를 부르고, 결과를 응답 `settlement { settled, cycleId, reportId, invoiceId }`에 그대로 실어요. 호출하는 곳은 기록 저장 하나예요 (P0는 당일 취소 인정이 없어 휴강으로 회차가 늘지 않고, 기록 수정은 회차 수가 바뀌지 않음).
2. 사이클 엔티티는 정홍준 담당이라 정산이 직접 잠그고 닫고 다음 사이클을 열어요. 회차 숫자(인정 회차 · 기간 · 휴강)와 리포트 생성은 김강민 담당이라 아래 인터페이스 2개로 불러요.
3. 리포트를 먼저 만들고 청구에 reportId를 넣어요. 리포트는 청구 ID를 갖지 않고, 리포트 쪽은 `invoices.report_id`로 청구를 찾아요.
4. 교육비 수정 API(`POST /invoices/{invoiceId}/adjustments`, 정홍준)는 청구 엔티티의 `adjustAmount`를 써요.

처리 순서와 규칙

- `@Transactional(propagation = MANDATORY)`: 기록 저장 트랜잭션 밖에서 부르면 예외예요. 리포트 생성이나 청구 저장이 실패하면 예외를 잡지 않아 기록 저장까지 전부 롤백돼요.
1. `TutoringRepository.findByIdForUpdate`로 **과외 행을 잠가요** (위 '사이클 구현 메모'의 진행 중 사이클 잠금). 과외가 없거나 삭제됐거나 ENDED면 `settled = false`.
2. 진행 중 사이클 조회. 없으면 `settled = false`.
3. 이 사이클 번호의 정책 = `TutoringPolicies.applicableTo(정책 목록, cycleNo)`. 없으면 `SETTLEMENT500_1` (데이터 오류).
4. `CycleSessionReader.countRecognized` < 정책 정산 회차면 `settled = false`. 인정 회차가 더 많은 경우는 P0에서 생기지 않아요(정산 회차 축소는 P1). 생기면 경고 로그를 남기고 그대로 정산해요. P1에서는 넘치는 회차의 cycle_id를 새 사이클로 옮기고, 옮긴 수가 새 사이클 정산 회차 이상이면 반복해요.
5. `cycle.settle(now)` → `CycleOpener.openNext(tutoring, now)`로 다음 사이클(cycleNo + 1)을 열어요. 시각은 주입받은 `Clock`(Asia/Seoul) 기준이에요.
6. `SettlementReportCreator.create(tutoringId, cycleId)` → reportId.
7. 청구 생성 `Invoice.issue(policy, billedCycleId, reportId, kind, amount, snapshot)`. 계좌는 그 정책에서 복사해요.
   - **후불**: kind = CURRENT, 청구 대상 = 이번 사이클, 이번 사이클 정책, **금액 = 수업료 그대로** (회차를 다 채웠으니까요. 인정 회차 × 회당 단가는 단가 버림 때문에 수업료보다 작을 수 있어요).
   - **선불**: kind = NEXT, 청구 대상 = 새 사이클, **새 사이클 번호의 정책**(예약된 수업료 변경 반영), 금액 = 그 정책 수업료.
   - 회차가 모자랄 때(수업 종료, UT 이후)만 인정 회차 × 회당 단가(`InvoiceAmountCalculator.shortfall`, 단가는 `Invoice.unitPriceOf`)예요. 수업 종료 청구는 `TutoringEndService`가 만들어요(#132).
   - 선불 첫 사이클 청구(FIRST)는 정산이 만들지 않아요 (과외 만들기 담당, 아래 '선불 첫 청구').
8. 결과 반환. 커밋 후 인공지능 초안 생성 · ‘정산 준비됨’ 알림은 비동기이고 아직 범위 밖이에요.

스냅샷 (`InvoiceSnapshot.of(policy, recognizedCount, cycleStartDate, canceledLessons)`, 키는 위 '교육비 구현 메모' 표)

| 키 | 후불 (CURRENT) | 선불 (NEXT) |
| --- | --- | --- |
| `recognizedCount` | 이번 사이클 인정 회차 | 방금 닫은(정산한) 사이클 인정 회차 |
| `unitPrice` · `settlementSessionCount` · `paymentTiming` | 이번 사이클 정책 | 새 사이클 정책 |
| `cycleStartDate` | `CycleSessionReader.period`의 시작일 | 방금 닫은 사이클 `CycleSessionReader.period`의 시작일 |
| `canceledLessons` | 이번 사이클 `canceledIn` | 방금 닫은 사이클 `canceledIn` |

인터페이스 (`com.sudam.domain.settlement.port`, 구현은 김강민). 둘 다 정산 실행이 과외 행을 잠근 뒤 같은 트랜잭션에서 불러요 (새 트랜잭션을 열지 않음). 구현은 `CycleSessionReader` → `session.service.SessionCycleReader`, `SettlementReportCreator` → `report.service.SettlementReportGenerator`이고 둘 다 `MANDATORY` 트랜잭션이에요. 임시 구현(`port.placeholder`)은 #27에서 지웠어요.

| 이름 | 메서드 | 계약 |
| --- | --- | --- |
| `CycleSessionReader` | `int countRecognized(Long tutoringId, Long cycleId)` | 그 사이클(cycle_id)의 is_recognized = TRUE 회차 수 = 기록 완료 + 인정 휴강. P0는 기록 완료 수. 없으면 0 |
| | `CyclePeriod period(Long tutoringId, Long cycleId)` | 인정 회차 MIN ~ MAX(session_date). `CyclePeriod(LocalDate start, LocalDate end)` |
| | `List<CanceledLesson> canceledIn(Long tutoringId, Long cycleId)` | 그 사이클 기간의 CANCELED 회차(인정 · 미인정 모두) 날짜순. `com.sudam.domain.invoice.entity.CanceledLesson`, cancelReason은 enum 이름 문자열. 없으면 빈 목록 |
| `SettlementReportCreator` | `Long create(Long tutoringId, Long cycleId)` | 방금 SETTLED로 바꾼 사이클의 정산 리포트 행(통계 · 진도 표, ai_status = PENDING 또는 기록이 부족하면 SKIPPED)을 만들고 id 반환. PENDING이면 커밋 뒤 AI 초안 생성 이벤트를 남김. 청구 ID는 갖지 않음. 실패하면 예외 (잡지 않음) |

**선불 첫 청구 (2.2.6)**: 과외 생성 때 사이클 1과 그 청구(kind = FIRST, report_id NULL)를 함께 만들어요. 사이클 1은 `CycleOpener.openNext(tutoring, now)`로 열고, 그 id를 FIRST 청구의 `billed_cycle_id`로 써요. [이미 받았어요]면 입금 행을 넣고 PAID.

**입금 상태**: [입금했어요]는 PENDING · PARTIAL에서만 CONFIRM_REQUESTED로 (먼저 누른 한 명). 선생님 [전액 입금 완료] · 일부 입금은 입금 행을 넣고(잔액보다 크면 잔액까지만, 6.3.1) 합계가 amount 이상이면 PAID, 미만이면 PARTIAL. [아직 안 들어옴]은 입금 합계에 따라 PENDING 또는 PARTIAL로 되돌리고 confirm_requested_*를 비워요. 입금 행 추가 · 취소와 상태 변경은 같은 트랜잭션.

**미납 잔액 (6.1.2)**: 같은 과외의 이전 청구 중 CANCELED가 아닌 것의 amount 합 − 취소되지 않은 입금 합. 이번 금액에 더하지 않고 별도 줄로 보여줘요.

**미입금 알림 (6.3.2, 선생님께)**: 매일 09:00 작업. 미입금 알림을 켠 과외의 청구 중 PENDING · PARTIAL이고 reminder_sent_at이 NULL이며 내일 수업(예정 회차 계산)이 있는 것 → 선생님 웹 푸시 1회 + reminder_sent_at. 다음 수업 일정이 없으면 notified_at + 7일 09:00. CONFIRM_REQUESTED · PAID가 되면 대상에서 빠져요(발송 취소). 구현 메모 (#163): `PushReminderScheduler.sendUnpaidReminders`(매일 09:00)가 `InvoiceRepository.findUnpaidReminderTargets`로 PENDING만 찾아요(입금 현황 `REMINDER_SCHEDULED`와 같은 기준, PARTIAL 제외). 학부모에게 보이는 청구만 보내요 — 리포트 없는 청구이거나 리포트를 보낸(SENT) 청구 (학부모 교육비 링크와 같은 기준). 내일 휴강이 아닌 회차가 있을 때만 푸시를 보내고, 기기 하나에라도 실제로 갔을 때만 `InvoiceService.markReminderSent`로 reminder_sent_at을 남겨요(기록이 실패하면 다음 날 다시 갈 수 있음). 다음 수업 일정이 없을 때의 notified_at + 7일은 아직 없어요 (notified_at을 쓰는 코드가 없어요). 선생님 토큰이 없거나 FCM 키가 없거나 발송이 모두 실패하면 기록하지 않아 다음 날 다시 시도해요. 한 청구가 실패해도 다른 청구는 계속 보내요.

**수업 종료 (7.1.2)**: 인정 회차 r. 후불이고 r > 0이면 kind = FINAL 청구(r × 회당 단가). 선불은 이미 받은 이번 사이클 청구가 입금 대기(입금 없음)면 금액을 r × 회당 단가로 바꾸고(adjusted_by = SYSTEM, 돌려 드릴 금액 없음), 입금됐으면 refundable_amount = (정산 회차 − r) × 회당 단가. r = 0이면 정산 · 리포트 없이 종료. 구현 메모 (#132): `POST /tutorings/{id}/end`(`TutoringEndService`), 금액 계산은 학생 상세 `endPreview`와 같은 `TutoringEndCalculator`예요. 선불은 받은 돈 기준이에요. 받은 돈 ≥ r × 단가면 받은 돈으로 마감(일부 입금이면 청구액을 받은 돈으로 낮춤)하고 refundable_amount = min((정산 회차 − r) × 단가, 받은 돈 − r × 단가)이에요. 덜 받았으면 청구액을 r × 단가로 바꿔요. r = 0이고 입금 전이면 그 청구를 취소해요. 사이클은 닫기만 하고 다음 사이클은 열지 않아요.

