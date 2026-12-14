# API — 학부모 링크

> 공통 규칙 · 응답 형식 · 성공/에러 코드: [README](./README.md)

## 학부모 링크

학부모가 카카오톡 메시지의 링크로 여는 화면용 API. **로그인 없이** 경로의 참여자 링크 토큰(`participants.link_token`)으로 본인을 확인한다 (`SecurityConfig.allowUris`의 `/api/v1/links/**`). `Authorization` 헤더를 보내지 않는다.

링크 확인 (ERD 9.1.1): 토큰으로 참여자 조회 → 삭제된 참여자 · 삭제된 과외 · 만료(`link_expires_at` 지남, 진행 중 과외는 만료 없음) · 학부모가 아님이면 모두 `PARTICIPANT404_1`. 어느 경우인지 구분해 알려 주지 않는다. 없는 토큰 반복 요청 제한은 아직 없다.

첫 입장 초대 수락 (#77): 학부모 링크 조회 API가 처음 호출되면 초대 수락으로 본다 (Hi-fi L-07 '링크를 연 순간 초대 수락'). 별도 엔드포인트 · 응답 필드는 없다. `notification_consent`가 `PENDING`일 때만 `AGREED`(+ `notification_consent_at`)로 바꾸고, 그때만 `link_shares`에 초대 수락 기록 1건(`kind = INVITE_ACCEPTED`, `channel = LINK_PAGE`, `status = VIEWED`, `sent_via = SYSTEM`)을 남긴다. 이미 `AGREED` · `REJECTED`면 바꾸지 않고, 동시에 열려도 기록은 1건이다. 조회가 실패(404)하면 수락도 남지 않는다. 수업 계획서 · 과외 안내 열기(`GET /api/v1/links/{token}`, 초대 카톡의 첫 링크) · 리포트 열기 · 보강 링크 열기가 모두 `ParticipantLinkService.acceptInvite`를 호출한다.

### 학부모 수업 계획서 · 과외 안내 열기 — `GET /api/v1/links/{token}` (`200`, `TUTORING200_4`)

초대 카카오톡(`INVITE` · `INVITE_RESEND`)의 [수업계획서 보기]로 여는 L-07 화면. 학부모가 처음 여는 링크라 위 '첫 입장 초대 수락'을 함께 처리한다. 커리큘럼 · 선생님 소개(4단계)가 생기기 전까지는 '과외 안내'(수업 · 정산 · 다가오는 일정)만 채운다.

```json
{
  "tutoringStatus": "ACTIVE",
  "header": { "teacherName": "한서윤", "subjects": "영어", "studentName": "윤서아" },
  "plan": null,
  "info": {
    "schedules": [ { "dayOfWeek": 1, "startTime": "18:00:00", "endTime": "20:00:00" } ],
    "textbooks": [ { "name": "수능특강" } ],
    "settlementSessionCount": 8,
    "paymentTiming": "PREPAID"
  },
  "upcoming": [ { "type": "FIRST_LESSON", "date": "2026-12-15", "startTime": "18:00:00" } ],
  "homeworkConsent": { "visible": true, "agreed": false }
}
```

| 필드 | 타입 | 설명 |
| --- | --- | --- |
| `tutoringStatus` | String | `ACTIVE` · `ENDED`. 종료 과외도 링크 만료(종료 + 30일) 전까지 열리므로 프론트가 안내를 바꾸는 데 쓴다 |
| `header.subjects` | String | 과목 표시 이름 ('영어 · 수학', 기타는 직접 입력값) |
| `plan` | null | 커리큘럼 · 선생님 소개. 4단계 전까지 항상 `null` |
| `info.schedules[]` | Array | 오늘 적용 중인 반복 일정. 요일(1=월~7=일) → 시작 시각 순 |
| `info.textbooks[]` | Array | 사용 중인 교재 (사용 종료 제외), 등록 순 |
| `info.settlementSessionCount` · `paymentTiming` | Integer · String | 진행 중 사이클에 적용되는 정책의 정산 회차 · 선불/후불 |
| `upcoming[]` | Array | 다가오는 수업 0~1건 (아래 규칙). 선생님 공유 일정은 PR-9 이후 같은 배열에 더한다 |
| `homeworkConsent.visible` | Boolean | 숙제 알림 동의 칸을 보일지 |
| `homeworkConsent.agreed` | Boolean | 학생 참여자의 `guardian_consent_at`이 있으면 true |

- **금액 · 계좌 · 연락처 · 상담 메모를 담지 않는다** (Hi-fi L-07 설명). 교육비는 학부모 교육비 화면에서 본다.
- `upcoming`: 오늘부터 8주 안에서 **지금 시각 이후** 첫 예정 회차(휴강 제외, 오늘 이미 시작한 수업 제외). 그 회차가 과외의 맨 첫 회차(생성일부터 휴강을 뺀 첫 회차)면 `FIRST_LESSON`, 아니면 `NEXT_LESSON`. 없으면(종료 과외 등) `[]`.
- `homeworkConsent.visible`: 현재 학년(학년도 기준 계산)이 초1~중2(1~8)이고 번호가 있는 학생 참여자가 있을 때만 true. 학년 '기타'는 나이를 알 수 없어 false. 동의 저장 API는 다음 PR.

| 상황 | HTTP | code |
| --- | --- | --- |
| 링크가 없거나 만료 · 폐기, 삭제된 참여자 · 과외, 학부모가 아님 | 404 | `PARTICIPANT404_1` |

### 학부모 정산 리포트 열기 — `GET /api/v1/links/{token}/reports/{reportId}` (`200`, `REPORT200_6`)

그 학부모 과외의 **보낸(SENT)** 리포트만 열린다. 처음 열면 `settlement_report_views`에 첫 열람 시각을 남겨 선생님 리포트 목록의 `viewedAt`에 나타난다. 다시 열어도 첫 열람 시각은 바뀌지 않는다. 학부모가 링크를 처음 연 것이면 위 '첫 입장 초대 수락'도 함께 처리한다.

```json
{
  "report": { "reportId": 21, "status": "SENT", "studentName": "윤서아", "period": { … }, "stats": { … }, "progress": [ … ], "understandingLevel": "MEDIUM", "parents": [] },
  "comment": "이번 달 서아는 …",
  "invoice": { "invoiceId": 2, "paymentTiming": "PREPAID", "settlementSessionCnt": 8, "amount": 360000, "recognizedCount": 8,
               "bankCode": "004", "bankName": "국민은행", "accountNumber": "12345601401492", "accountLast4": "1492", "accountHolder": "한서윤", … },
  "teacherName": "한서윤",
  "sentAt": "2026-10-01T09:20:00"
}
```

- `report`: 선생님 `GET /reports/{reportId}`와 같은 형식이고 `parents`는 `[]`.
- `invoice`: 리포트와 함께 보낸 교육비 안내(취소되지 않은 청구). 선생님 `GET /reports/{reportId}/invoice`와 같은 형식이다. 학부모가 리포트 화면에서 바로 입금할 수 있게 **전체 계좌번호**(`accountNumber`, 숫자만)를 담는다(피그마 L-04, #108 리뷰 결정). `accountLast4`도 그대로 준다. 함께 보낸 청구가 없으면 `null`.
- 응답은 DTO로만 만든다. 코멘트 출처 · 확인 시각 · 발송 방법 같은 선생님용 값은 담지 않는다.

| 상황 | HTTP | code |
| --- | --- | --- |
| `reportId`가 숫자가 아님 | 400 | `COMMON400` |
| 링크가 없거나 만료 · 폐기, 삭제된 참여자 · 과외, 학부모가 아님 | 404 | `PARTICIPANT404_1` |
| 리포트가 없음 · 다른 과외의 리포트 · 아직 보내지 않음 | 404 | `REPORT404_1` |

### 학부모 교육비 안내 열기 — `GET /api/v1/links/{token}/invoices/{invoiceId}` (`200`, `INVOICE200_5`)

카카오톡 교육비 카드(`FIRST_INVOICE` '계좌 보기' · `PAYMENT_RESEND` '교육비 보기')로 여는 교육비 화면 (Hi-fi L-04 교육비 블록). 정산 리포트 화면(L-04)의 교육비 카드도 리포트 응답의 `invoice.invoiceId`로 이 API를 불러 그린다 (리포트 응답에는 입금 상태가 없다). 학부모가 링크를 처음 연 것이면 위 '첫 입장 초대 수락'도 함께 처리한다.

```json
{
  "invoiceId": 301,
  "invoiceName": "다음 8회차",
  "studentName": "윤서아",
  "teacherName": "한서윤",
  "amount": 315000,
  "paymentTiming": "PREPAID",
  "settlementSessionCount": 8,
  "adjustmentReason": "휴강 1회 차감",
  "status": "PENDING",
  "paidAmount": 0,
  "balance": 315000,
  "confirmRequestedAt": null,
  "account": { "bankCode": "004", "bankName": "국민은행", "accountNumber": "11053743162800", "accountHolder": "한서윤" }
}
```

| 필드 | 타입 | 설명 |
| --- | --- | --- |
| `invoiceName` | String | `첫 N회차` · `다음 N회차` · `이번 N회차` · `마지막 정산` (입금 현황과 같은 규칙) |
| `amount` | Integer | 최종 교육비 (수정 반영) |
| `paymentTiming` · `settlementSessionCount` | String · Integer | '정산 단위 (8회, 선불)' 줄. 청구 시점 스냅샷 |
| `adjustmentReason` | String | 마지막 금액 수정 사유. 고친 적 없으면 `null` |
| `status` | String | `PENDING`(입금 대기) · `CONFIRM_REQUESTED`(확인 대기, "선생님 확인을 기다리고 있어요") · `PARTIAL`(일부 입금) · `PAID`("✓ 선생님이 입금을 확인했어요") |
| `paidAmount` · `balance` | Integer | 선생님이 확인한 입금 합계 · 남은 금액 |
| `confirmRequestedAt` | String | [입금했어요]를 누른 시각. 없으면 `null` |
| `account.accountNumber` | String | **전체 계좌번호** (숫자만). [계좌 복사]용 (Hi-fi 댓글 11-27). 학부모 정산 리포트의 `invoice.accountNumber`도 같은 값이다 |

- 정산 리포트와 함께 보낼 청구(`report_id` 있음)는 그 리포트를 보낸(SENT) 뒤에만 열린다. 보내기 전에는 선생님이 금액을 고칠 수 있어서다. 리포트 없이 만든 청구(선불 첫 청구 등)는 바로 열린다.
- [입금했어요] 버튼은 `status`가 `PENDING` · `PARTIAL`일 때만 보인다.
- 금액 계산 근거(회당 단가 · 인정 회차 · 휴강)와 지난 미납 잔액 줄은 아직 담지 않는다.

| 상황 | HTTP | code |
| --- | --- | --- |
| `invoiceId`가 숫자가 아님 | 400 | `COMMON400` |
| 링크가 없거나 만료 · 폐기, 삭제된 참여자 · 과외, 학부모가 아님 | 404 | `PARTICIPANT404_1` |
| 청구가 없음 · 다른 과외의 청구 · 취소된 청구 · 함께 보낼 정산 리포트를 아직 보내지 않음 | 404 | `INVOICE404_1` |

### 학부모 [입금했어요] — `POST /api/v1/links/{token}/invoices/{invoiceId}/confirm-requests` (`200`, `INVOICE200_6`)

본문 없음. 청구 행을 잠그고(`SELECT … FOR UPDATE`) `PENDING` · `PARTIAL`이면 `CONFIRM_REQUESTED`로 바꾸고 `confirm_requested_by`(누른 학부모) · `confirm_requested_at`을 남긴다. 두 학부모가 동시에 눌러도 먼저 누른 한 명만 남고 나중 요청은 409다. 응답은 교육비 안내 열기와 같은 형식(요청 후 상태)이다. 초대 수락은 처리하지 않는다.

- 선생님 입금 현황(`GET /invoices`)의 `statusLine`이 `PARENT_CONFIRMED`('학부모님이 [입금했어요]를 눌렀어요 · 날짜')가 된다. 선생님 푸시 알림은 알림 기능이 생기면 붙인다.
- 선생님이 [아직 안 들어옴]으로 되돌리면 다시 누를 수 있다.

| 상황 | HTTP | code |
| --- | --- | --- |
| 링크가 없거나 만료 · 폐기, 학부모가 아님 | 404 | `PARTICIPANT404_1` |
| 청구가 없음 · 다른 과외의 청구 · 취소된 청구 · 함께 보낼 정산 리포트를 아직 보내지 않음 | 404 | `INVOICE404_1` |
| 이미 확인 대기 · 입금 완료 | 409 | `INVOICE409_5` |

### 학부모 보강 링크 열기 — `GET /api/v1/links/{token}/makeup-requests/{makeupRequestId}` (`200`, `MAKEUP200_1`)

카카오톡 보강 카드(`kind = MAKEUP`)의 [날짜 고르기]로 여는 '보강 날짜 선택' 화면. 그 학부모 과외의 보강 요청만 열린다. 학부모가 링크를 처음 연 것이면 위 '첫 입장 초대 수락'도 함께 처리한다.

```json
{
  "canceledDate": "2026-10-08",
  "status": "SENT",
  "candidates": [
    { "index": 0, "date": "2026-10-10", "startTime": "18:00", "isExpired": false },
    { "index": 1, "date": "2026-10-11", "startTime": "14:00", "isExpired": false }
  ]
}
```

- `canceledDate`: 휴강한 수업 날짜 (안내 문구 '{M월 D일 (요일)} 수업이 선생님 사정으로 휴강되었어요').
- `status`: `SENT`(선택 대기) · `SELECTED`(확정, '이미 일정 확정' 화면) · `OTHER_DATE_REQUESTED`(다른 날짜 요청).
- `candidates[].index`: 후보 순번. 답변의 `candidateIndex`로 보낸다.
- `candidates[].isExpired`: 시작 시각이 서버 시각을 지난 후보. 모두 `true`면 '후보날짜 만료' 화면.
- 학생 · 선생님 이름과 종료 시각은 화면에 없어 담지 않는다.

| 상황 | HTTP | code |
| --- | --- | --- |
| `makeupRequestId`가 숫자가 아님 | 400 | `COMMON400` |
| 링크가 없거나 만료 · 폐기, 삭제된 참여자 · 과외, 학부모가 아님 | 404 | `PARTICIPANT404_1` |
| 보강 요청이 없음 · 다른 과외의 요청 | 404 | `MAKEUP404_2` |

### 학부모 보강 답변 — `PUT /api/v1/links/{token}/makeup-requests/{makeupRequestId}/answer` (`200`, `MAKEUP200_2`)

후보 하나로 확정하거나 다른 날짜를 요청한다. 화면의 후보와 '다른 날짜'가 한 목록이고 하단 버튼 하나로 보내므로 API도 하나다. 응답은 보강 링크 열기와 같은 형식(답변 후 상태)이다.

```json
{ "choice": "CANDIDATE", "candidateIndex": 1 }
{ "choice": "OTHER_DATE" }
```

| 필드 | 타입 | 필수 | 설명 |
| --- | --- | --- | --- |
| `choice` | String | O | `CANDIDATE`(후보 확정) · `OTHER_DATE`(다른 날짜 요청) |
| `candidateIndex` | Integer | `CANDIDATE`일 때 O | 고른 후보 순번 (0~2). `OTHER_DATE`면 무시 |

- `CANDIDATE`: 고른 후보로 보강 예정 회차(`session_type = MAKEUP`, `status = SCHEDULED`, `schedule_id` NULL, 후보의 날짜 · 시작 · 종료 시각)를 만들고 요청을 `SELECTED`(`selected_by` · `selected_at` · `makeup_session_id`)로 바꾼다. 이 회차는 일정 daily에 보강으로 보인다.
- `OTHER_DATE`: 요청을 `OTHER_DATE_REQUESTED`(`other_date_requested_at`)로 바꾼다. 후보가 모두 만료돼도 보낼 수 있고, 이미 `OTHER_DATE_REQUESTED`면 처음 요청 시각을 그대로 두고 성공한다.
- 이미 확정(`SELECTED`)이면 어느 답변이든, 다른 날짜를 요청한 뒤 후보 확정이면 `MAKEUP409_4`. 실패하면 보강 회차도 남지 않는다.
- 이미 확정된 요청에 지난 후보로 답하면 후보 검사가 먼저라 `MAKEUP400_4`가 나간다.
- 두 학부모의 동시 선택은 아직 막지 않는다 (ERD `makeup_requests` 구현 메모).

| 상황 | HTTP | code |
| --- | --- | --- |
| `choice` 없음 · 잘못된 값, `CANDIDATE`인데 `candidateIndex` 없음(`result.candidateIndexPresent`), 순번이 0~2 밖 | 400 | `COMMON400` |
| 없는 후보 · 지난 후보 | 400 | `MAKEUP400_4` |
| 링크가 없거나 만료 · 폐기, 삭제된 참여자 · 과외, 학부모가 아님 | 404 | `PARTICIPANT404_1` |
| 보강 요청이 없음 · 다른 과외의 요청 | 404 | `MAKEUP404_2` |
| 이미 답한 요청 (확정 뒤 어느 답변이든, 다른 날짜 요청 뒤 확정) | 409 | `MAKEUP409_4` |

---
