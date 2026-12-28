# API — 학부모 링크 · 학생 링크

> 공통 규칙 · 응답 형식 · 성공/에러 코드: [README](./README.md)

## 학부모 링크

학부모가 카카오톡 메시지의 링크로 여는 화면용 API. **로그인 없이** 경로의 참여자 링크 토큰(`participants.link_token`)으로 본인을 확인한다 (`SecurityConfig.allowUris`의 `/api/v1/links/**`). `Authorization` 헤더를 보내지 않는다.

링크 확인 (ERD 9.1.1): 토큰으로 참여자 조회 → 삭제된 참여자 · 삭제된 과외 · 탈퇴한 선생님의 과외 · 만료(`link_expires_at` 지남, 진행 중 과외는 만료 없음) · 학부모가 아님이면 모두 `PARTICIPANT404_1`. 어느 경우인지 구분해 알려 주지 않는다. 없는 토큰 반복 요청 제한은 아직 없다.

첫 입장 초대 수락 (#77): 학부모 링크 조회 API가 처음 호출되면 초대 수락으로 본다 (Hi-fi L-07 '링크를 연 순간 초대 수락'). 별도 엔드포인트 · 응답 필드는 없다. `notification_consent`가 `PENDING`일 때만 `AGREED`(+ `notification_consent_at`)로 바꾸고, 그때만 `link_shares`에 초대 수락 기록 1건(`kind = INVITE_ACCEPTED`, `channel = LINK_PAGE`, `status = VIEWED`, `sent_via = SYSTEM`)을 남기고 선생님께 웹 푸시 '{학생} {호칭}이 초대를 수락했어요 · 링크로 보는 중'을 보낸다 (#162). 학생은 호칭이 없어 '{학생} 학생이 초대를 수락했어요 · 링크로 보는 중'(가안)이다. 이미 `AGREED` · `REJECTED`면 바꾸지 않고, 동시에 열려도 기록은 1건이다. 조회가 실패(404)하면 수락도 남지 않는다. 수업 계획서 · 과외 안내 열기(`GET /api/v1/links/{token}`, 초대 카톡의 첫 링크) · 리포트 열기 · 보강 링크 열기가 모두 `ParticipantLinkService.acceptInvite`를 호출한다. 단, **만 14세 미만(현재 학년 초1~중2 · 학년 기타) 학생은 보호자 동의가 있을 때만** 수락한다 — 동의가 곧 초대 수락이라, 동의 전이거나 철회한 뒤 학생이 링크를 열어도 `PENDING` 그대로이고 기록 · 알림도 없다.

### 학부모 수업 계획서 · 과외 안내 열기 — `GET /api/v1/links/{token}` (`200`, `TUTORING200_4`)

초대 카카오톡(`INVITE` · `INVITE_RESEND`)의 [수업계획서 보기]로 여는 L-07 화면. 학부모가 처음 여는 링크라 위 '첫 입장 초대 수락'을 함께 처리한다. 커리큘럼으로 만든 과외(#151)면 `plan`(수업 계획서)을 함께 채우고, 아니면 `plan`은 `null`이라 '과외 안내'(수업 · 정산 · 다가오는 일정)만 보인다 (HI-FI L-07 '초대 페이지 겸용').

```json
{
  "tutoringStatus": "ACTIVE",
  "header": { "teacherName": "한서윤", "subjects": "영어", "studentName": "윤서아" },
  "plan": {
    "periodLabel": "3개월", "frequencyLabel": "주 2회", "totalLessons": 24,
    "goalLine": "중위권 → 12월 기말고사 내신 대비",
    "textbooks": { "main": "개념원리 중2", "sub": "쎈 중2" },
    "stages": [ { "sortOrder": 1, "periodLabel": "1~2주", "name": "진단과 개념", "content": "진단 테스트로 약한 단원 찾기, 시험 범위 개념 정리" } ],
    "teacherIntro": "수학이 막막한 중학생에게 개념부터 차근차근 잡아 주는 선생님이에요.",
    "editedAt": null
  },
  "info": {
    "schedules": [ { "dayOfWeek": 1, "startTime": "18:00", "endTime": "20:00" } ],
    "textbooks": [ { "name": "수능특강" } ],
    "settlementSessionCount": 8,
    "paymentTiming": "PREPAID"
  },
  "upcoming": [
    { "type": "FIRST_LESSON", "date": "2026-12-15", "startTime": "18:00", "category": null },
    { "type": "SHARED_EVENT", "date": "2026-12-22", "startTime": null, "category": "EXAM" }
  ],
  "homeworkConsent": { "visible": true, "agreed": false }
}
```

| 필드 | 타입 | 설명 |
| --- | --- | --- |
| `tutoringStatus` | String | `ACTIVE` · `ENDED`. 종료 과외도 링크 만료(종료 + 30일) 전까지 열리므로 프론트가 안내를 바꾸는 데 쓴다 |
| `header.subjects` | String | 과목 표시 이름 ('영어 · 수학', 기타는 직접 입력값) |
| `plan` | Object | 수업 계획서 (9.2.5). 커리큘럼으로 만든 과외가 아니면 `null` |
| `plan.periodLabel` · `frequencyLabel` · `totalLessons` | - | '3개월 · 주 2회 · 모두 24회' |
| `plan.goalLine` | String | 목표 한 줄. 상담 메모는 원문도, 규칙으로 만든 반영 문구(선생님 화면 T-27의 `memoReflections`)도 넣지 않는다 (HI-FI L-07) |
| `plan.textbooks` | Object | 고른 주교재 `main` · 부교재 `sub` 이름 |
| `plan.stages[]` | Array | 단계별 계획 (순서 · 기간 · 이름 · 내용) |
| `plan.teacherIntro` | String | 선생님 소개 = 소개서 '한 줄 소개'. 소개서 전문이 열린(결제 승인) 선생님만, 아니면 `null`(유료 내용) |
| `plan.editedAt` | DateTime | 과외를 만든 뒤 선생님이 계획을 고쳤으면 그 시각 → '선생님이 계획을 수정했어요'. 만들기 전 초안 단계의 수정 · 고친 적 없음이면 `null` |
| `info.schedules[]` | Array | 오늘 적용 중인 반복 일정. 요일(1=월~7=일) → 시작 시각 순 |
| `info.textbooks[]` | Array | 사용 중인 교재 (사용 종료 제외), 등록 순 |
| `info.settlementSessionCount` · `paymentTiming` | Integer · String | 진행 중 사이클에 적용되는 정책의 정산 회차 · 선불/후불 |
| `upcoming[]` | Array | L-07 '다가오는 일정'. 다가오는 수업 0~1건 + 선생님이 공유한 일정 (아래 규칙) |
| `upcoming[].type` | String | `FIRST_LESSON` · `NEXT_LESSON` · `SHARED_EVENT`(공유 일정) |
| `upcoming[].startTime` | String \| null | 수업 시작 시각. 공유 일정은 하루 일정이라 `null` |
| `upcoming[].category` | String \| null | 공유 일정 종류 `EXAM`(학교 시험) · `TEXTBOOK_FEE`(교재비) · `BIRTHDAY`(생일) · `CONSULT`(상담) · `ETC`(기타). 수업은 `null` |
| `homeworkConsent.visible` | Boolean | 숙제 알림 동의 칸을 보일지 |
| `homeworkConsent.agreed` | Boolean | 학생 참여자의 `guardian_consent_at`이 있으면 true |

- **금액 · 계좌 · 연락처 · 상담 메모를 담지 않는다** (Hi-fi L-07 설명). 교육비는 학부모 교육비 화면에서 본다.
- `upcoming` 수업: 오늘부터 8주 안에서 **지금 시각 이후** 첫 예정 회차(휴강 제외, 오늘 이미 시작한 수업 제외). 그 회차가 과외의 맨 첫 회차(생성일부터 휴강을 뺀 첫 회차)면 `FIRST_LESSON`, 아니면 `NEXT_LESSON`.
- `upcoming` 공유 일정(#137, 9.2.5): 이 과외의 선생님 일정 중 '학부모님 링크에도 보이기'(`share_with_parent`)를 켠 · 지우지 않은 것, 오늘부터 8주 안. **종류 · 날짜만** 담고 메모는 넣지 않는다.
- 정렬은 날짜 순, 같은 날이면 수업이 먼저다. 종료한 과외는 수업 · 공유 일정 모두 없이 `[]`.
- `homeworkConsent.visible`: 현재 학년(학년도 기준 계산)이 초1~중2(1~8)이거나 학년 '기타'(초1~5를 여기에 입력)이고, 번호가 있는 학생 참여자가 있을 때만 true. 동의 저장은 아래 '학부모 자녀 알림 동의'.

| 상황 | HTTP | code |
| --- | --- | --- |
| 링크가 없거나 만료 · 폐기, 삭제된 참여자 · 과외, 학부모가 아님 | 404 | `PARTICIPANT404_1` |

### 학부모 자녀 알림 동의 — `POST /api/v1/links/{token}/guardian-consent` (`200`, `TUTORING200_10`)

L-07의 '숙제 알림 동의' 체크 (#125). 만 14세 미만(초1~중2 · 학년 기타) 학생에게 숙제 카톡을 보내려면 보호자 동의가 필요하다. 요청 본문은 없다.

```json
{ "agreed": true, "agreedAt": "2026-12-18T15:00:00" }
```

| 필드 | 타입 | 설명 |
| --- | --- | --- |
| `agreed` | Boolean | 항상 `true` |
| `agreedAt` | DateTime | 처음 동의한 시각 |

- 학생 참여자 행에 `guardian_consent_at`(동의 시각) · `guardian_consent_by`(이 학부모)를 남긴다. 이미 동의했으면 바꾸지 않고 처음 값을 돌려준다 (멱등). 학생 행을 잠근 뒤(`SELECT … FOR UPDATE`) 읽어서 두 학부모가 동시에 눌러도 처음 동의만 남는다.
- 동의할 수 있는 조건은 위 `homeworkConsent.visible`과 같다 (현재 학년 초1~중2 또는 학년 기타 + 번호 있는 학생 참여자).
- 만 14세 미만 학생은 **보호자 동의가 곧 초대 수락**이다 (학생에게 초대 카톡을 보내지 않는다, [share.md](./share.md) '학생 초대 조건'). 학생이 `PENDING`이면 동의와 함께 `AGREED`(+ `notification_consent_at`)가 된다. 학부모가 한 일이라 발송 기록 '초대 수락'과 선생님 알림은 남기지 않는다. 수신 거부(`REJECTED`)는 그대로 둔다. 이 규칙 전에 동의해 수락 대기로 남아 있던 학생은 마이그레이션 `V18`이 수락(`AGREED`)으로 맞췄다. 학부모 본인의 초대 수락은 처리하지 않는다. 철회는 아래 '동의 철회'.
- 동의하면 L-07의 `homeworkConsent.agreed`가 `true`, 학생 상세의 학생 `receiveStatus`가 '자녀 동의 대기'에서 '링크로 보는 중'(`LINK`)으로 바뀌고, 학생에게 숙제 카톡(`HOMEWORK`)을 보낼 수 있다 ([share.md](./share.md) '학생 숙제 조건').

| 상황 | HTTP | code |
| --- | --- | --- |
| 링크가 없거나 만료 · 폐기, 삭제된 참여자 · 과외, 학부모가 아님 | 404 | `PARTICIPANT404_1` |
| 동의가 필요 없는 과외 (중3 이상 · 학생 번호 없음 · 학생 참여자 없음) | 409 | `TUTORING409_3` |

### 학부모 자녀 알림 동의 철회 — `DELETE /api/v1/links/{token}/guardian-consent` (`200`, `TUTORING200_12`)

L-07 '숙제 알림 동의' 체크 해제. 요청 본문은 없다.

```json
{ "agreed": false, "agreedAt": null }
```

- 학생 행의 `guardian_consent_at` · `guardian_consent_by`를 비운다 (이력은 남기지 않는다). 만 14세 미만은 동의가 곧 초대 수락이라 학생이 `AGREED`면 `PENDING`으로 되돌린다(`notification_consent_at`도 비움). 수신 거부(`REJECTED`)는 그대로 둔다.
- 동의하지 않은 상태에서 불러도 같은 응답이다 (멱등). 동의와 같이 학생 행을 잠근 뒤 처리한다. 선생님 알림은 없다.
- 철회하면 L-07의 `homeworkConsent.agreed`가 `false`, 학생 상세의 학생 `receiveStatus`가 '자녀 동의 대기'로 돌아가고, 학생에게 숙제 카톡을 보낼 수 없다(`SHARE409_5`). 다시 동의하면 다시 수락된다.

| 상황 | HTTP | code |
| --- | --- | --- |
| 링크가 없거나 만료 · 폐기, 삭제된 참여자 · 과외, 학부모가 아님 | 404 | `PARTICIPANT404_1` |
| 동의가 필요 없는 과외 (중3 이상 · 학생 번호 없음 · 학생 참여자 없음) | 409 | `TUTORING409_3` |

### 학부모 캘린더 구독 주소 — `POST /api/v1/links/{token}/calendar-subscription` (`200`, `SCHEDULE200_7`)

L-07 '다가오는 일정' 아래 [내 캘린더에 추가] (9.2.3, #137). 앱을 설치하지 않은 학부모도 구글 · 애플 캘린더로 수업 일정을 구독한다. 그 학부모의 살아 있는 주소가 있으면 그대로, 없으면 새로 발급한다 (학부모마다 1개, `calendar_subscriptions.owner_type = PARTICIPANT`). 요청 본문은 없다.

```json
{
  "feedUrl": "https://api.sudam.app/cal/{token}.ics",
  "webcalUrl": "webcal://api.sudam.app/cal/{token}.ics",
  "googleUrl": "https://calendar.google.com/calendar/r?cid=webcal%3A%2F%2Fapi.sudam.app%2Fcal%2F{token}.ics",
  "issuedAt": "2026-12-14T15:00:00"
}
```

- 응답 모양은 선생님 구독 주소([schedule.md](./schedule.md#캘린더-구독-512))와 같다. [구글 캘린더]는 `googleUrl`, [애플 캘린더]는 `webcalUrl`을 연다.
- 구독했는지는 서버에 남기지 않는다. 버튼 자리의 '내 캘린더에 수업 일정을 구독했어요 ✓'는 프론트가 같은 기기에 기억한다 (L-07 설명).
- 행동 API라 초대 수락은 하지 않는다 (`resolveParent`만). 학부모가 스스로 재발급하는 API는 없다. 선생님이 링크를 재발급하거나 받는 사람을 삭제하면 그 학부모의 구독도 폐기된다 (`CalendarSubscriptionService.revokeForParticipant`, #124에서 호출).
- 피드(`GET /cal/{token}.ics`) 내용
  - 범위는 오늘 기준 과거 4주 ~ 미래 8주다. 그 과외 하나의 수업 · 휴강(`[휴강] …`) · 보강(`[보강] …`) · 시간 변경과 공유 일정(종일, 제목은 선생님 피드와 같은 '학교 시험 · 서아')을 담는다.
  - 수업 제목은 선생님 피드와 같다: 성을 뺀 학생 이름 + 과목 `서아 영어 수업` (#200, QA 기획 요청으로 '영어 수업 (수담)'에서 바꿈). **금액 · 메모는 넣지 않는다.**
  - 종료한 과외는 지금 이후 수업 · 일정을 뺀다.
  - 링크가 닫히면(참여자 삭제 · 과외 삭제 · 선생님 탈퇴 · 종료 + 30일 만료) 피드도 404 `SCHEDULE404_4`다.

| 상황 | HTTP | code |
| --- | --- | --- |
| 링크가 없거나 만료 · 폐기, 삭제된 참여자 · 과외, 학부모가 아님 | 404 | `PARTICIPANT404_1` |

### 학부모 정산 리포트 열기 — `GET /api/v1/links/{token}/reports/{reportId}` (`200`, `REPORT200_6`)

그 학부모 과외의 **보낸(SENT)** 리포트만 열린다. 처음 열면 `settlement_report_views`에 첫 열람 시각을 남겨 선생님 리포트 목록의 `viewedAt`에 나타난다. 다시 열어도 첫 열람 시각은 바뀌지 않는다. 학부모가 링크를 처음 연 것이면 위 '첫 입장 초대 수락'도 함께 처리한다.

```json
{
  "report": { "reportId": 21, "status": "SENT", "studentName": "윤서아", "period": { … }, "stats": { … }, "progress": [ … ], "understandingLevel": "MEDIUM", "parents": [] },
  "comment": "이번 달 서아는 …",
  "invoice": { "invoiceId": 2, "paymentTiming": "PREPAID", "settlementSessionCnt": 8, "amount": 360000, "previousUnpaidAmount": 0, "recognizedCount": 8,
               "bankCode": "004", "bankName": "국민은행", "accountNumber": "12345601401492", "accountLast4": "1492", "accountHolder": "한서윤", … },
  "teacherName": "한서윤",
  "sentAt": "2026-10-01T09:20:00"
}
```

- `report`: 선생님 `GET /reports/{reportId}`와 같은 형식이고 `parents`는 `[]`.
- `invoice`: 리포트와 함께 보낸 교육비 안내(취소되지 않은 청구). 선생님 `GET /reports/{reportId}/invoice`와 같은 형식이다. 학부모가 리포트 화면에서 바로 입금할 수 있게 **전체 계좌번호**(`accountNumber`, 숫자만)를 담는다(피그마 L-04, #108 리뷰 결정). `accountLast4`도 그대로 준다. 금액을 고쳤으면 마지막 사유(`adjustmentReason`)도 담긴다 (#239). 함께 보낸 청구가 없으면 `null`.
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
  "previousUnpaidAmount": 120000,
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
| `previousUnpaidAmount` | Integer | 지난 미납 잔액. 같은 과외의 앞선 청구(취소 제외) 잔액 합, 없으면 0. `amount`에 더하지 않고 교육비 아래 별도 줄로 보여 준다 (L-04 ⑤, 9.2.4) |
| `confirmRequestedAt` | String | [입금했어요]를 누른 시각. 없으면 `null` |
| `account.accountNumber` | String | **전체 계좌번호** (숫자만). [계좌 복사]용 (Hi-fi 댓글 11-27). 학부모 정산 리포트의 `invoice.accountNumber`도 같은 값이다 |

- 정산 리포트와 함께 보낼 청구(`report_id` 있음)는 그 리포트를 보낸(SENT) 뒤에만 열린다. 보내기 전에는 선생님이 금액을 고칠 수 있어서다. 리포트 없이 만든 청구(선불 첫 청구 등)는 바로 열린다.
- [입금했어요] 버튼은 `status`가 `PENDING` · `PARTIAL`일 때만 보인다.
- 계산 근거는 L-04 설명대로 정산 단위(`settlementSessionCount` · `paymentTiming`)와 조정 사유(`adjustmentReason`)다. 회당 단가 · 인정 회차 · 휴강은 선생님 리포트 교육비(`GET /reports/{reportId}/invoice`)와 학부모 리포트의 `invoice`에 있다. 조정 사유는 세 응답 모두 같은 값이다.

| 상황 | HTTP | code |
| --- | --- | --- |
| `invoiceId`가 숫자가 아님 | 400 | `COMMON400` |
| 링크가 없거나 만료 · 폐기, 삭제된 참여자 · 과외, 학부모가 아님 | 404 | `PARTICIPANT404_1` |
| 청구가 없음 · 다른 과외의 청구 · 취소된 청구 · 함께 보낼 정산 리포트를 아직 보내지 않음 | 404 | `INVOICE404_1` |

### 학부모 [입금했어요] — `POST /api/v1/links/{token}/invoices/{invoiceId}/confirm-requests` (`200`, `INVOICE200_6`)

본문 없음. 청구 행을 잠그고(`SELECT … FOR UPDATE`) `PENDING` · `PARTIAL`이면 `CONFIRM_REQUESTED`로 바꾸고 `confirm_requested_by`(누른 학부모) · `confirm_requested_at`을 남긴다. 두 학부모가 동시에 눌러도 먼저 누른 한 명만 남고 나중 요청은 409다. 응답은 교육비 안내 열기와 같은 형식(요청 후 상태)이다. 초대 수락은 처리하지 않는다.

- 선생님 입금 현황(`GET /invoices`)의 `statusLine`이 `PARENT_CONFIRMED`('학부모님이 [입금했어요]를 눌렀어요 · 날짜')가 된다. 선생님께 웹 푸시 '{학생} 학부모님이 [입금했어요]를 눌렀어요 · 통장 확인 후 체크해 주세요'를 보낸다 (#162).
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
  ],
  "selectedDate": null,
  "selectedStartTime": null
}
```

- `canceledDate`: 휴강한 수업 날짜 (안내 문구 '{M월 D일 (요일)} 수업이 선생님 사정으로 휴강되었어요').
- `status`: `SENT`(선택 대기) · `SELECTED`(확정, '이미 일정 확정' 화면) · `OTHER_DATE_REQUESTED`(다른 날짜 요청).
- `candidates[].index`: 후보 순번. 답변의 `candidateIndex`로 보낸다.
- `candidates[].isExpired`: 시작 시각이 서버 시각을 지난 후보. 모두 `true`면 '후보날짜 만료' 화면.
- `selectedDate` · `selectedStartTime`: 확정된 보강 날짜(yyyy-MM-dd) · 시작 시각(HH:mm). 일정 daily의 `makeup`과 같은 이름이다. 고른 후보가 아니라 보강 회차에서 읽어, 확정한 뒤 선생님이 시간을 바꾸면 바뀐 시각이 나온다. 확정 전이거나 그 보강이 다시 휴강되면(`status`는 `SELECTED` 그대로) 둘 다 `null`이다 (#238).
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

- `CANDIDATE`: 고른 후보로 보강 예정 회차(`session_type = MAKEUP`, `status = SCHEDULED`, `schedule_id` NULL, 후보의 날짜 · 시작 · 종료 시각)를 만들고 요청을 `SELECTED`(`selected_by` · `selected_at` · `makeup_session_id`)로 바꾼다. 이 회차는 일정 daily에 보강으로 보인다. 선생님께 웹 푸시 '{학생} 학부모님이 {M월 d일 (요일) HH:mm} 보강을 골랐어요 · 일정에 넣었어요'를 보낸다 (#162).
- `OTHER_DATE`: 요청을 `OTHER_DATE_REQUESTED`(`other_date_requested_at`)로 바꾼다. 후보가 모두 만료돼도 보낼 수 있고, 이미 `OTHER_DATE_REQUESTED`면 처음 요청 시각을 그대로 두고 성공한다. 처음 요청할 때만 선생님께 웹 푸시 '{학생} 학부모님이 다른 날짜를 요청했어요'를 보낸다 (#162).
- 이미 확정(`SELECTED`)이면 어느 답변이든, 다른 날짜를 요청한 뒤 후보 확정이면 `MAKEUP409_4`. 실패하면 보강 회차도 남지 않는다.
- 이미 확정된 요청에 지난 후보로 답하면 후보 검사가 먼저라 `MAKEUP400_4`가 나간다.
- 요청 행을 잠근 뒤(`SELECT … FOR UPDATE`) 답해서, 두 학부모가 동시에 고르면 먼저 고른 한 명만 남고 나중 요청은 `MAKEUP409_4`다. 선생님 [다시 보내기]와 겹쳐도 서로 덮어쓰지 않는다.

| 상황 | HTTP | code |
| --- | --- | --- |
| `choice` 없음 · 잘못된 값, `CANDIDATE`인데 `candidateIndex` 없음(`result.candidateIndexPresent`), 순번이 0~2 밖 | 400 | `COMMON400` |
| 없는 후보 · 지난 후보 | 400 | `MAKEUP400_4` |
| 링크가 없거나 만료 · 폐기, 삭제된 참여자 · 과외, 학부모가 아님 | 404 | `PARTICIPANT404_1` |
| 보강 요청이 없음 · 다른 과외의 요청 | 404 | `MAKEUP404_2` |
| 이미 답한 요청 (확정 뒤 어느 답변이든, 다른 날짜 요청 뒤 확정) | 409 | `MAKEUP409_4` |

### 학부모 수업 근황 열기 — `GET /api/v1/links/{token}/sessions/{sessionId}/lesson-update` (`200`, `RECORD200_3`)

카카오톡 오늘 근황 카드(`LESSON_UPDATE`)의 [근황 보기]로 여는 '수업 근황' 화면 (12/24 디자인 '수업 근황 링크', #216). `sessionId`는 카톡 공유의 `sourceId`(기록한 회차 ID)다. 학부모가 링크를 처음 연 것이면 위 '첫 입장 초대 수락'도 함께 처리한다. 열면 이 사람에게 보낸 그 회차 근황 카톡이 발송 기록 '확인함'이 된다 (#232).

```json
{
  "studentName": "윤서아", "teacherName": "한서윤", "date": "2026-09-30",
  "cycle": { "noInCycle": 7, "settlementSessionCount": 8 },
  "understanding": "HIGH", "previousHomeworkResult": "DONE",
  "progress": [ { "textbookName": "수능특강", "progressUnit": "CUSTOM", "customUnitLabel": "강", "endPosition": 5 } ],
  "nextHomework": "수능특강 영어 7강 예습", "observationMemo": null,
  "recentUpdates": [
    { "date": "2026-09-28", "progress": [ { "textbookName": "수능특강", "progressUnit": "CUSTOM", "customUnitLabel": "강", "endPosition": 4 } ] },
    { "date": "2026-09-26", "progress": [ { "textbookName": "수능특강", "progressUnit": "CUSTOM", "customUnitLabel": "강", "endPosition": 3 } ] }
  ]
}
```

| 필드 | 설명 |
| --- | --- |
| `cycle` | 수업 현황 'n/N'. 그 회차가 속한 사이클의 인정 회차 중 몇 번째인지(`noInCycle`)와 그 사이클 정책의 정산 회차. 기록 저장 응답과 같은 계산이다 |
| `progress[]` | 오늘 진도, 교재 ID 순. [안 함] 교재는 없고, 모두 [안 함]이면 빈 배열 |
| `previousHomeworkResult` · `nextHomework` | 기록에 없으면 `null` |
| `observationMemo` | **항상 `null`**. 관찰 메모는 선생님만 보는 비공개 값이다 (#232). 화면이 '선생님 코멘트' 칸을 지우면 필드도 지운다 |
| `recentUpdates[]` | 지난 근황: 이 회차 날짜보다 **앞선 날짜**의 기록 최대 3회, 최신순. 날짜와 교재별 진도만 담는다. 같은 날 기록끼리는 서로 넣지 않는다 |

- 수업을 종료한 과외도 링크가 열려 있는 동안(종료 + 30일) 볼 수 있다. 화면 하단 [확인했어요]는 서버 동작이 없다(화면 닫기).

| 상황 | HTTP | code |
| --- | --- | --- |
| 링크가 없거나 만료 · 폐기, 삭제된 참여자 · 과외, 학부모가 아님 | 404 | `PARTICIPANT404_1` |
| 회차가 없거나, 그 과외의 회차가 아니거나, 기록 전 회차 | 404 | `RECORD404_5` |

### 학부모 다음 숙제 열기 — `GET /api/v1/links/{token}/sessions/{sessionId}/homework` (`200`, `RECORD200_4`)

카카오톡 다음 숙제 카드(`HOMEWORK`)의 [숙제 보기]로 여는 '다음 숙제 안내' 화면 (12/24 디자인 '숙제 안내 링크', #216). 학생용은 아래 '학생 다음 숙제 열기'이고 응답이 같다. 학부모가 링크를 처음 연 것이면 위 '첫 입장 초대 수락'도 함께 처리한다. 열면 이 사람에게 보낸 그 회차 숙제 카톡이 발송 기록 '확인함'이 된다 (#232).

```json
{ "teacherName": "한서윤", "date": "2026-09-30", "textbooks": ["수능특강 영어"], "nextHomework": "7강 예습" }
```

- `textbooks`: 그 회차 진도에 들어간 교재 이름, 교재 ID 순. **이해도는 담지 않는다.**
- `nextHomework`: 숙제 카톡은 다음 숙제가 빈 회차로 보낼 수 없지만(`SHARE409_2`), 보낸 뒤 기록에서 숙제를 지웠으면 404 대신 `null`이다.

| 상황 | HTTP | code |
| --- | --- | --- |
| 링크가 없거나 만료 · 폐기, 삭제된 참여자 · 과외, 학부모가 아님 | 404 | `PARTICIPANT404_1` |
| 회차가 없거나, 그 과외의 회차가 아니거나, 기록 전 회차 | 404 | `RECORD404_5` |

---

## 학생 링크

학생이 카카오톡 초대 · 숙제 메시지의 링크(`/s/{token}`)로 여는 화면용 API (#167). **로그인 없이** 경로의 학생 참여자 링크 토큰으로 본인을 확인한다 (`SecurityConfig.allowUris`의 `/api/v1/student-links/**`). `Authorization` 헤더를 보내지 않는다.

링크 확인: 열림 기준은 학부모 링크와 같다(삭제된 참여자 · 삭제된 과외 · 만료면 404). 학생이 아니면(학부모 토큰) `PARTICIPANT404_1`이고, 반대로 학부모 링크 API에 학생 토큰을 넣어도 `PARTICIPANT404_1`이다. 처음 열면 학부모와 같은 '첫 입장 초대 수락'을 처리해 학생 상세의 받는 사람 상태가 '초대 대기'에서 넘어가고, 선생님께 학생 문구로 수락 푸시를 보낸다.

### 학생 링크 열기 — `GET /api/v1/student-links/{token}` (`200`, `TUTORING200_9`)

학생 초대 카톡의 [수업 보기]와 숙제 카톡의 링크로 여는 화면. 피그마 학생 화면(L-06 학생 홈)은 데모데이 이후라, 선생님 · 과목 · 학생과 다가오는 수업만 준다.

```json
{
  "tutoringStatus": "ACTIVE",
  "header": { "teacherName": "한서윤", "subjects": "영어", "studentName": "윤서아" },
  "upcoming": [
    { "type": "NEXT_LESSON", "date": "2026-12-21", "startTime": "18:00", "category": null }
  ]
}
```

| 필드 | 타입 | 설명 |
| --- | --- | --- |
| `tutoringStatus` | String | `ACTIVE` · `ENDED`. 종료 과외도 링크 만료(종료 + 30일) 전까지 열린다 |
| `header` | Object | 학부모 수업 계획서 · 과외 안내의 `header`와 같다 |
| `upcoming[]` | Array | 학부모 수업 계획서 · 과외 안내의 `upcoming[]`과 같은 값 · 규칙 (다가오는 수업 0~1건 + 공유 일정) |

- **금액 · 계좌 · 연락처 · 정산 정보 · 수업 계획서 · 숙제 동의 칸을 담지 않는다.**

| 상황 | HTTP | code |
| --- | --- | --- |
| 링크가 없거나 만료 · 폐기, 삭제된 참여자 · 과외, 학생이 아님 | 404 | `PARTICIPANT404_1` |

### 학생 다음 숙제 열기 — `GET /api/v1/student-links/{token}/sessions/{sessionId}/homework` (`200`, `RECORD200_4`)

학생 카카오톡 다음 숙제 카드(`HOMEWORK`)의 [숙제 보기]로 여는 화면 (#216). 응답 · 규칙은 위 '학부모 다음 숙제 열기'와 같다. 학생이 링크를 처음 연 것이면 초대 수락으로 처리한다. 열면 이 사람에게 보낸 그 회차 숙제 카톡이 발송 기록 '확인함'이 된다 (#232).

- 학생 숙제 조건(숙제 알림 켜짐 · 보호자 동의)은 **보낼 때**(`POST /shares`) 검사하고, 링크를 열 때는 다시 보지 않는다.

| 상황 | HTTP | code |
| --- | --- | --- |
| 링크가 없거나 만료 · 폐기, 삭제된 참여자 · 과외, 학생이 아님 | 404 | `PARTICIPANT404_1` |
| 회차가 없거나, 그 과외의 회차가 아니거나, 기록 전 회차 | 404 | `RECORD404_5` |
