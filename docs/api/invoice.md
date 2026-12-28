# API — 교육비

> 공통 규칙 · 응답 형식 · 성공/에러 코드: [README](./README.md)

## 교육비

선생님 수입 탭. **내 과외**(삭제되지 않음)의 청구만 다룬다. 금액 이름은 공통 '금액 이름' 참고.

### 입금 현황 조회 — `GET /api/v1/invoices?month=YYYY-MM` (`200`, `INVOICE200_1`)

`month` 생략 시 한국 시간 이번 달. 페이징 없음.

- **대상**: 취소(CANCELED)가 아닌 청구 중 ① 안내일(`notified_at`, 없으면 `created_at`)이 그 달 안이거나 ② 그 달 이전이고 `balance`가 남은 것(PENDING · PARTIAL · CONFIRM_REQUESTED). 종료된 과외 포함.
- **정렬**: CONFIRM_REQUESTED → PENDING → PARTIAL → PAID, 같은 상태는 안내일 최신순 → `invoiceId` 큰 순.

```json
{
  "confirmRequestedCount": 1,
  "unpaidCount": 2,
  "summary": { "totalAmount": 720000, "paidAmount": 120000, "unpaidAmount": 600000 },
  "items": [
    {
      "invoiceId": 12, "tutoringId": 3, "studentName": "서아", "invoiceName": "이번 8회차",
      "amount": 360000, "paidAmount": 120000, "balance": 240000, "previousUnpaidAmount": 0,
      "status": "PARTIAL", "statusLine": { "type": "PARTIAL_PAID", "at": "2026-11-15T20:00:00" },
      "reportId": 5, "notifiedAt": "2026-11-10T19:02:11", "createdAt": "2026-11-10T18:40:03",
      "parents": [ { "participantId": 12, "label": "MOTHER" } ]
    }
  ]
}
```

- 건수와 `summary`는 `items`에서 더한다: `confirmRequestedCount` = CONFIRM_REQUESTED 수, `unpaidCount` = 미완료(PENDING · PARTIAL · CONFIRM_REQUESTED) 수, `summary`는 `amount` · `paidAmount` · `balance` 합.
- `studentName`: 과외 삭제 시 `null`. `invoiceName`: FIRST `첫 N회차` / NEXT `다음 N회차` / CURRENT `이번 N회차` / FINAL `마지막 정산` (N = `settlementSessionCount`).
- `reportId`: 함께 보낸 리포트, 선불 첫 청구 등은 `null`. `notifiedAt`: 첫 안내 시각, 안 보냈으면 `null`.
- `parents`: 그 과외의 카톡 공유를 받을 수 있는 학부모. 입금 안내 다시 보내기(`POST /shares`, `PAYMENT_RESEND`)의 받는 사람. 형식은 리포트 조회와 같다. 입금 확인 · 다시 보내기 확인 응답의 `item`에도 있다.
- `statusLine` (위에서 먼저 맞는 것, 계산값):

| 순서 | `type` | 조건 | `at` |
| --- | --- | --- | --- |
| 1 | `PARENT_CONFIRMED` | CONFIRM_REQUESTED | `confirm_requested_at` |
| 2 | `PARTIAL_PAID` | PARTIAL | 마지막 유효 입금 확인 시각 |
| 3 | `NONE` | PAID | `null` |
| 4 | `RESENT` | `renotified_at` 있음 | 다시 보낸 시각 |
| 5 | `REMINDER_SCHEDULED` | 미입금 알림 켜짐 + `reminder_sent_at` 없음 + PENDING (수업 전날 09:00 알림을 보내면 `reminder_sent_at`이 채워져 이 줄에서 빠진다, #163) | `null` |
| 6 | `NOT_SENT` | `notified_at` 없음 | `null` |
| 7 | `NONE` | 그 외 | `null` |

에러: `month` 형식 오류(`2026-13`, `2026-1` 등) `COMMON400`, `result`는 `{ "month": "월은 YYYY-MM 형식이어야 합니다." }`.

### 입금 확인 — `POST /api/v1/invoices/{invoiceId}/payments` (`201`, `INVOICE201_1`)

선생님이 확인한 입금([전액 입금 완료] · 일부 입금)을 기록한다. 청구 행을 잠그고(FOR UPDATE) 입금 추가와 상태 변경을 한 트랜잭션에서 한다. 합계 ≥ `amount`면 PAID, 아니면 PARTIAL (CONFIRM_REQUESTED에서도 같음). 학부모 알림은 없다.

| 요청 필드 (본문 생략 가능) | 제약 | 설명 |
| --- | --- | --- |
| `amount` | 1 이상 | 없으면 `balance` 전부, `balance`보다 크면 `balance`까지만 |
| `confirmedAt` | `yyyy-MM-ddTHH:mm:ss` (KST) | 입금 확인 시각(월별 합계 기준). 없으면 요청 시각 |

응답 `{ paymentId, appliedAmount, item }` — `item`은 입금 현황 `items[]`와 같은 형식.
예: 360,000원 청구에 `120000` → PARTIAL, `balance` 240000. 이어서 `300000` → `appliedAmount` 240000, PAID.
`Idempotency-Key`: **선택** (프론트 적용 후 필수로 바꾼다). 보내면 위 '멱등 키' 규칙대로 같은 키의 재요청은 입금을 다시 기록하지 않는다. 보내지 않으면 같은 요청을 두 번 보낼 때 두 번 기록된다(잔액은 넘지 않음).

| 상황 | HTTP | code |
| --- | --- | --- |
| `amount` ≤ 0 (`result: { "amount": "입금 금액은 1원 이상이어야 합니다." }`), 깨진 JSON | 400 | `COMMON400` |
| 청구 없음 · 남의 과외 · 삭제된 과외 | 404 | `INVOICE404_1` |
| 취소된 청구 / 이미 입금 완료 | 409 | `INVOICE409_1` / `INVOICE409_3` |

### 입금 안내 다시 보내기 확인 — `POST /api/v1/invoices/{invoiceId}/renotifications` (`200`, `INVOICE200_4`)

프론트가 [카톡으로 입금 안내 다시 보내기]의 카카오톡 공유 창을 띄운 **뒤** 호출한다. 청구 행을 잠그고 `renotified_at`을 요청 시각으로 남긴다(마지막 시각으로 덮어씀). 요청 본문 없음. 같은 청구로 만든 REQUESTED 공유(`POST /shares`, `PAYMENT_RESEND`)도 함께 `SENT`(`sent_via: MANUAL`)로 바꾼다. 카카오 웹훅은 UT 이후.

응답은 입금 현황 `items[]` 한 줄과 같은 형식이다. 입금 대기(PENDING)면 `statusLine`이 `{ "type": "RESENT", "at": 다시 보낸 시각 }`('카톡으로 입금 안내를 다시 보냈어요')이 된다. 확인 대기 · 일부 입금은 `statusLine` 순서상 `PARENT_CONFIRMED` · `PARTIAL_PAID`가 먼저 보인다.

| 상황 | HTTP | code |
| --- | --- | --- |
| 청구 없음 · 남의 과외 · 삭제된 과외 | 404 | `INVOICE404_1` |
| 취소된 청구 / 이미 입금 완료 | 409 | `INVOICE409_1` / `INVOICE409_3` |

### 정산 리포트 교육비 안내 조회 — `GET /api/v1/reports/{reportId}/invoice` (`200`, `INVOICE200_2`)

T-14 정산 리포트의 교육비 안내 블록. `invoices.report_id = reportId`인 취소 안 된 청구 1건을 돌려준다. 리포트는 청구 ID를 갖지 않으므로 청구 쪽에서 바로 찾는다. 요청 본문 없음.

```json
{
  "invoiceId": 301,
  "paymentTiming": "PREPAID",
  "settlementSessionCnt": 8,
  "billedCycleStartDate": "2026-09-14",
  "unitPrice": 45000,
  "canceledCount": 0,
  "deductionAmount": 0,
  "calculatedAmount": 360000,
  "amount": 360000,
  "adjustmentReason": null,
  "previousUnpaidAmount": 120000,
  "recognizedCount": 8,
  "bankCode": "004",
  "bankName": "국민은행",
  "accountNumber": "12345601401492",
  "accountLast4": "1492",
  "accountHolder": "한서윤"
}
```

- 키 이름 · 순서는 노션 명세와 같다. `settlementSessionCnt` · `paymentTiming` · `unitPrice` · `calculatedAmount` · `amount`는 청구 컬럼 값이다.
- `recognizedCount`: '인정 회차 × 회당 단가' 줄의 회차. 정산 없이 만든 선불 첫 청구(FIRST)는 null이고, 이때 프론트는 `settlementSessionCnt`를 보여 준다.
- 입금 계좌(`bankCode` · `bankName` · `accountNumber` · `accountLast4` · `accountHolder`)는 청구 시점 스냅샷이라 이후 과외 계좌를 바꿔도 이 청구는 그대로다. `bankCode`는 금융결제원 3자리, 목록에 없는 '기타' 은행이면 null이고 `bankName`에 직접 입력한 이름이 온다. 짧은 이름('국민') · 로고는 프론트가 `bankCode`로 찾는다. `accountNumber`는 전체 번호(숫자만)다. 학부모 정산 리포트 링크도 같은 응답을 써서 학부모가 바로 입금할 수 있게 한다(#108 리뷰 결정).
- `previousUnpaidAmount`: 지난 미납 잔액. 같은 과외에서 이 청구보다 먼저 만든 취소 안 된 청구들의 잔액 합이고, 없으면 0. `amount`에 더하지 않고 교육비 아래 '지난 미납 잔액 OO원' 별도 줄로 보여 준다(T-14 ⑥, 6.1.2). 입금 현황의 같은 이름 필드와 같은 계산이다(#182).
- `adjustmentReason`: 마지막 금액 수정 사유. 고친 적 없으면 `null`. 학부모 교육비 화면([link.md](./link.md))의 같은 이름 필드와 같은 값이고, 학부모 정산 리포트의 `invoice`에도 담긴다. 수업 종료 때 서버가 금액을 바꿨으면 그 사유가 온다 (#239).
- `canceledCount`: 청구 스냅샷 휴강 내역(`canceledLessons`) 개수. `deductionAmount` · `billedCycleStartDate`는 공통 '금액 이름' 참고.
- 예: 후불 회차 부족(인정 5 · 정산 8 · 단가 45,000 · 자동 계산 225,000) → `deductionAmount` 135,000. 단가 버림(수업료 100,000 · 3회 → 단가 33,333)은 3 × 33,333 < 100,000이어도 0.

| 상황 | HTTP | code |
| --- | --- | --- |
| `reportId`가 숫자가 아님 | 400 | `COMMON400` |
| 리포트에 취소 안 된 청구가 없음 · 남의 과외 · 삭제된 과외의 리포트 | 404 | `INVOICE404_1` |

### 교육비 수정 — `POST /api/v1/invoices/{invoiceId}/adjustments` (`200`, `INVOICE200_3`)

T-14 교육비 수정 시트 [저장]. 청구 행을 잠그고(FOR UPDATE) 금액 변경과 수정 이력 1행(`invoice_amount_adjustments`, `adjusted_by = TEACHER`)을 한 트랜잭션에서 남긴다. `calculatedAmount`는 바뀌지 않는다. 같은 금액이면 아무것도 바꾸지 않고 200. 상태는 입금 합계로 다시 정하되 확인 대기(CONFIRM_REQUESTED)는 바뀐 금액을 다 받은 경우가 아니면 유지한다. 학부모 알림 · 리포트 다시 만들기는 없다.

| 요청 필드 | 필수 | 제약 |
| --- | --- | --- |
| `amount` | O | 0 이상 10,000,000 이하 (원) |
| `reason` | O | 공백 아님, 200자 이내. 교육비 카드 '금액 수정 사유' |

```json
{ "amount": 375000, "reason": "교재비 15,000원 추가" }
```

응답은 교육비 안내 조회와 같은 구조다. 예: 360,000원 청구를 위 요청으로 수정 → `amount` 375000, `calculatedAmount` 360000, `adjustmentReason` '교재비 15,000원 추가'.

| 상황 | HTTP | code |
| --- | --- | --- |
| 필드 검증 실패 (`result`에 필드별 메시지, 예: `{ "amount": "교육비는 0원 이상이어야 합니다." }`), 깨진 JSON | 400 | `COMMON400` |
| 청구 없음 · 남의 과외 · 삭제된 과외 | 404 | `INVOICE404_1` |
| 취소된 청구 / 이미 받은 금액보다 적게 / 함께 보낸 리포트가 발송 완료(SENT) | 409 | `INVOICE409_1` / `INVOICE409_2` / `INVOICE409_4` |

---
