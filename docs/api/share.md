# API — 카카오톡 공유

> 공통 규칙 · 응답 형식 · 성공/에러 코드: [README](./README.md)

## 카카오톡 공유

학부모 · 학생에게 가는 메시지는 모두 선생님의 카카오톡 공유로 나간다. 흐름: ① `POST /shares`로 메시지를 받고 공유 기록을 `REQUESTED`로 남긴다 → ② 프론트가 카카오 공유 창을 띄운다 → ③ 보낸 뒤 확인을 부르면 그 공유가 `SENT`(`MANUAL`)가 된다. 정산 리포트 · 입금 안내 다시 · 시간 변경은 원인 데이터의 확인 API(`POST /reports/{id}/send` · `POST /invoices/{id}/renotifications` · `POST /time-changes/{id}/apply`)가 원인과 함께 바꾸고, 그 외 종류는 [보냈어요] `POST /shares/{shareId}/sent`가 바꾼다. 카카오가 메시지 전달 성공을 알려 주면 웹훅이 그 공유를 `SENT`(`WEBHOOK`)로 바꾼다 (아래 '카카오톡 공유 웹훅').

### 공유 정보 생성 — `POST /api/v1/shares` (`201`, `SHARE201_1`)

```json
{ "kind": "SETTLEMENT_REPORT", "sourceId": 21, "participantId": 12 }
```

| 필드 | 타입 | 필수 | 설명 |
| --- | --- | --- | --- |
| `kind` | String | O | 공유 종류. 지금은 `SETTLEMENT_REPORT`(정산 리포트) · `PAYMENT_RESEND`(입금 안내 다시) · `LESSON_UPDATE`(오늘 근황) · `HOMEWORK`(다음 숙제) · `INVITE`(과외 초대) · `INVITE_RESEND`(초대 다시) · `FIRST_INVOICE`(첫 교육비 안내) · `MAKEUP`(보강 날짜 선택) · `TIME_CHANGE`(수업 시간 변경) · `LESSON_PLAN`(수업 계획서)만 지원 |
| `sourceId` | Long | 초대 계열 외 O | `SETTLEMENT_REPORT` = 리포트 ID, `PAYMENT_RESEND` · `FIRST_INVOICE` = 청구 ID(`FIRST_INVOICE`는 과외 만들기 응답의 `firstInvoice.invoiceId`), `LESSON_UPDATE` · `HOMEWORK` = 기록한 회차 ID(`sessions.id`, 기록 저장 응답의 `sessionId`), `MAKEUP` = 보강 요청 ID(보강 요청 응답의 `makeupRequestId`), `TIME_CHANGE` = 시간 바꾸기 요청 ID(`timeChangeId`), `LESSON_PLAN` = 커리큘럼 ID(`curriculumId`). `INVITE` · `INVITE_RESEND`는 받지 않는다(보내도 무시) |
| `participantId` | Long | O | 받는 사람 (그 과외의 학부모, `INVITE` · `INVITE_RESEND` · `HOMEWORK`는 학생도). 리포트 조회 · 입금 현황의 `parents[].participantId`, 과외 만들기 응답의 `participants[].participantId` |

```json
{
  "shareId": 501,
  "url": "https://sudam.app/l/{토큰}/reports/21",
  "title": "윤서아 학생 8회차 정산 리포트",
  "description": "수업 8/8회 · 숙제 수행률 88% · 다음 8회차 교육비 360,000원",
  "buttonTitle": "링크로 보기"
}
```

- `url`: 받는 사람의 링크 화면. `{app.link.base-url}/l/{token}/reports/{reportId}`(리포트) · `/l/{token}/invoices/{invoiceId}`(교육비) · `/l/{token}/makeup-requests/{makeupRequestId}`(보강 날짜 선택) · `/l/{token}`(근황 · 숙제 · 초대, 링크 루트). **학생이 받는 초대 · 숙제는 학생 링크 `/s/{token}`**([link.md](./link.md) '학생 링크'). base-url은 로컬 `http://localhost:8081`, 개발 서버 `${FRONT_BASE_URL}`. 토큰은 참여자마다 하나다.
- `SETTLEMENT_REPORT`: 제목 `{학생} 학생 {진행한 회차}회차 정산 리포트`(피그마 카드 '8회차 정산 리포트'. 학부모 링크 'N회차 수업을 모두 마무리했어요'와 같은 숫자라, 수업 종료로 정산 회차를 다 채우지 못한 리포트도 어긋나지 않는다. 3차 QA), 설명 `수업 {진행}/{정산}회 · 숙제 수행률 {n}% · {청구 이름} 교육비 {금액}원`(숙제 결과 · 함께 보낸 청구가 없으면 그 부분은 뺀다), 버튼 `링크로 보기`. **코멘트를 확인한 리포트만** 공유할 수 있다(발송 확인과 같은 규칙). 이미 보낸 리포트도 다시 공유할 수 있다.
- `PAYMENT_RESEND`: 제목 `{학생} 학생 교육비 안내`, 설명 `{청구 이름} 교육비 {금액}원`(일부 입금이면 ` · 남은 금액 {잔액}원`), 버튼 `교육비 보기`. 학부모 교육비 화면 API는 아직 없다.
- `LESSON_UPDATE`: 제목 `{학생} 학생 오늘 수업 근황`, 설명 `이해도 {상/중/하} · 지난 숙제 {완료/일부 완료/안 함} · 다음 숙제 {내용}`(지난 숙제 결과 · 다음 숙제가 없으면 그 부분은 뺀다. 관찰 메모는 비공개라 넣지 않는다, #232), 버튼 `근황 보기`, 링크는 학부모 수업 근황 화면(`/l/{token}/sessions/{sessionId}/lesson-update`, [link.md](./link.md)). 피그마 카톡 예시에 버튼이 없어 다른 카드와 같은 '~ 보기' 형식으로 정했다 (#216).
- `HOMEWORK`: 제목 `다음 숙제`, 설명 `{선생님} 선생님 · {다음 숙제} 다음 수업 전까지 해오세요.`, 버튼 `숙제 보기`, 링크는 다음 숙제 화면(학부모 `/l/{token}/sessions/{sessionId}/homework`, 학생 `/s/{token}/sessions/{sessionId}/homework`, #216)(Figma `카카오톡 발송 예시/다음 숙제`, #167). 학부모 · 학생 공통 문구다. 다음 숙제가 빈 회차는 보낼 수 없다. 학생에게 보내려면 아래 '학생 숙제 조건'을 채워야 한다.
- `LESSON_PLAN`: 학생 상세 · 커리큘럼 보기의 [학부모님께 수업 계획서 다시 보내기] (9.2.5). 제목 `{학생} 학생 수업 계획서`, 설명 `목표, 교재, 기간별 진도, 수업 구성을 확인해 주세요`, 버튼 `수업 계획서 보기`, 링크는 L-07 루트(`/l/{token}`, 수업 계획서가 함께 보임). 과외로 만든 내 커리큘럼만 보낼 수 있고 아니면 `CURRICULUM404_1`. 기록의 `source_type`은 `CURRICULUM`. 상담 단계(과외 없음) 계획서는 디자인 · 데모에 없어 다루지 않는다.
- `INVITE` · `INVITE_RESEND`: 제목 `과외 초대`, 설명 `{선생님} 선생님이 {학생} 학생 과외에 초대했습니다. 첫 수업 전에 수업 계획서를 확인해주세요. 회차, 근황, 일정, 교육비를 여기서 확인하세요.`, 버튼 `수업계획서 보기`(Figma `카카오톡 발송 예시/과외 초대`). 두 종류는 메시지가 같고 기록의 `kind`만 다르다. 원인 데이터가 없어 기록의 `source_type` · `source_id`는 `NULL`이다. **초대 수락 여부와 관계없이** 만들 수 있다: 수락은 어느 링크든 처음 열 때 처리되고(#77) 이미 `AGREED`면 다시 열어도 바뀌지 않는다. [초대 링크 다시 보내기]를 언제 보일지는 프론트가 받는 사람 상태로 정한다. **학생에게 보내면** 설명 `{선생님} 선생님이 {학생} 학생 과외에 초대했습니다. 다음 수업 일정을 여기서 확인하세요.`, 버튼 `수업 보기`, 링크는 학생 링크(`/s/{token}`)다 (피그마에 학생 예시가 없어 정한 문구, #167).
- `FIRST_INVOICE`: 제목 `첫 교육비 안내`, 설명 `{학생} 학생 {청구 이름} 교육비 {금액}원 · 입금 계좌`(예: `윤서아 학생 첫 8회차 교육비 360,000원 · 입금 계좌`), 버튼 `계좌 보기`(Figma S19). **첫 청구(`invoices.kind = FIRST`)만** 보낼 수 있고, 다음 청구는 `PAYMENT_RESEND`로 보낸다. 취소 · 입금 완료 청구는 `PAYMENT_RESEND`와 같이 막는다.
- `MAKEUP`: 제목 `보강 날짜를 골라주세요`, 설명 `{M월 D일 (요일)} 수업이 선생님 사정으로 휴강되었습니다. 편한 보강 날짜를 선택해주세요.`(날짜는 휴강한 회차), 버튼 `날짜 고르기`(Figma `카카오톡 발송 예시/보강날짜`). 기록은 `source_type = MAKEUP_REQUEST`. **보강 요청 상태와 초대 수락 여부는 따지지 않는다.** 이미 고른(`SELECTED`) · 다른 날짜를 요청한(`OTHER_DATE_REQUESTED`) 요청인지는 학부모가 링크를 열 때(#94) 막는다. 수락 대기(`PENDING`) 학부모도 링크를 열면 수락된다(#77).
- `TIME_CHANGE`: 제목 `수업 시간이 바뀌었어요`, 설명 `{M월 D일 (요일)} 수업이 {HH:mm} 시작으로 바뀌었어요`, 버튼 `일정 보기`(학부모 링크 첫 화면). 기록은 `source_type = TIME_CHANGE`. **반영 전(`REQUESTED`) 요청만** 보낼 수 있다. 보낸 뒤 `POST /api/v1/time-changes/{id}/apply`가 이 기록을 `SENT`로 바꾼다.
- 근황 · 숙제는 **기록한 회차만** 공유할 수 있다. 과외의 근황 공유 빈도(`parent_update_frequency`)와 관계없이 보낼 수 있다. 근황은 학부모만, 숙제는 학부모 · 학생이 받는다. 받는 사람이 `url`의 회차 화면을 열면 발송 기록이 확인함이 된다. 피드 설명은 길면 잘린다.
- 같은 종류 · 같은 원인 · 같은 받는 사람의 이전 `REQUESTED`는 `DISMISSED`로 바뀐다 (공유 창을 여러 번 열어도 할 일은 1건). 같은 회차의 근황과 숙제는 서로 정리하지 않는다. 초대처럼 원인이 `NULL`이면 `NULL`끼리 같은 원인으로 본다.
- 받는 사람: 그 과외의 삭제되지 않은 학부모이고 링크 토큰이 있어야 한다. 학생은 `INVITE` · `INVITE_RESEND` · `HOMEWORK`만 받을 수 있고, 다른 종류를 학생에게 보내면 `SHARE404_1`이다. 받지 않기(`receive_method = NONE`) · 수신 거부(`notification_consent = REJECTED`)면 보낼 수 없다. 초대 수락 대기(`PENDING`)는 보낼 수 있다.
- 학생 숙제 조건 (#167): 학생 상세 공유 설정의 학생 숙제 알림(`homework_notify_enabled`)이 켜져 있어야 하고, 현재 학년이 초1~중2(1~8)이거나 학년 '기타'면 보호자 동의(`guardian_consent_at`)도 있어야 한다. 아니면 `SHARE409_5`. 학부모에게 보내는 숙제는 이 조건을 보지 않는다.
- 학생 초대 조건: 현재 학년이 초1~중2(1~8)이거나 학년 '기타'(초1~5를 여기에 입력)인 학생에게는 보호자 동의 전이면 `INVITE` · `INVITE_RESEND`를 보내지 않는다. `SHARE409_6`이고 공유 기록을 남기지 않는다. 이 학생은 학부모가 L-07에서 숙제 알림에 동의하면 바로 초대 수락이 되고, 그 뒤로는 학생 링크를 보낼 수 있다 (3차 QA, #246). 프론트는 받는 사람 `receiveStatus`가 `GUARDIAN_CONSENT_PENDING`이면 버튼을 막는다 ([link.md](./link.md) '학부모 자녀 알림 동의'). 그래서 과외 만들기 응답의 `studentInviteQueued`도 이 학생은 `false`다 ([tutoring.md](./tutoring.md)). 중3 이상 학생은 지금처럼 초대 링크를 열 때 수락된다.

| 상황 | HTTP | code |
| --- | --- | --- |
| `kind` · `participantId` 없음(`result`에 필드별 메시지), 없는 `kind` 값, 깨진 JSON | 400 | `COMMON400` |
| 아직 지원하지 않는 종류 / `sourceId` 없음 | 400 | `SHARE400_1` / `SHARE400_2` |
| 받는 사람이 없음 · 다른 과외 · 삭제됨 · 받을 수 없는 역할(학생은 초대 · 숙제만) · 링크 없음 | 404 | `SHARE404_1` |
| 리포트 없음 · 남의 리포트 / 청구 없음 · 남의 청구 | 404 | `REPORT404_1` / `INVOICE404_1` |
| 회차 없음 · 남의 과외 회차 · 기록하지 않은 회차 (근황 · 숙제) | 404 | `SHARE404_2` |
| 보강 요청 없음 · 남의 보강 요청 | 404 | `MAKEUP404_2` |
| 시간 바꾸기 요청 없음 · 남의 요청 / 이미 반영 · 대체된 요청 | 404 / 409 | `SESSION404_2` / `SESSION409_7` |
| 코멘트 확인 전 리포트 | 409 | `REPORT409_2` |
| 취소된 청구 / 입금 완료된 청구 | 409 | `INVOICE409_1` / `INVOICE409_3` |
| 수신 거부한 받는 사람 | 409 | `SHARE409_1` |
| 다음 숙제가 빈 회차로 `HOMEWORK` | 409 | `SHARE409_2` |
| 첫 청구(`FIRST`)가 아닌 청구로 `FIRST_INVOICE` | 409 | `SHARE409_3` |
| 학생 숙제 알림이 꺼진 학생 · 보호자 동의가 없는 초1~중2 · 학년 기타 학생에게 `HOMEWORK` | 409 | `SHARE409_5` |
| 초1~중2 · 학년 기타 학생이 보호자 동의 전인데 `INVITE` · `INVITE_RESEND` | 409 | `SHARE409_6` |

### 공유 보냄 처리 — `POST /api/v1/shares/{shareId}/sent` (`200`, `SHARE200_1`)

선생님이 공유 창에서 보낸 뒤 [보냈어요]를 누르면 부른다. `shareId`는 공유 정보 생성 응답의 값이다. 요청 본문은 없다.

```json
{ "shareId": 501, "status": "SENT", "sentAt": "2026-10-01T21:00:00" }
```

- `INVITE` · `INVITE_RESEND` · `FIRST_INVOICE` · `LESSON_UPDATE` · `HOMEWORK` · `MAKEUP` · `LESSON_PLAN`만 처리한다. 정산 리포트 · 입금 안내 다시 · 시간 변경은 각자의 확인 API를 쓴다.
- `REQUESTED`면 `SENT` · `sent_via = MANUAL` · `sent_at = 지금`. 이미 `SENT`면 아무것도 바꾸지 않고 처음 보낸 시각을 돌려준다 (멱등).
- 후속 처리: `FIRST_INVOICE`면 그 청구 행을 잠그고 `invoices.notified_at`에 공유를 처음 보낸 시각(`sent_at`)을 남긴다. 이미 있으면 덮어쓰지 않는다. 다른 종류는 후속 처리 없음.

| 상황 | HTTP | code |
| --- | --- | --- |
| `shareId`가 숫자가 아님 | 400 | `COMMON400` |
| 확인 API가 따로 있는 종류 · 서버가 남긴 기록(일정 공유 · 초대 수락) | 400 | `SHARE400_3` |
| 공유 기록 없음 · 다른 선생님의 기록 | 404 | `SHARE404_3` |
| 보내지 않기로 정리된(`DISMISSED`) 공유 | 409 | `SHARE409_4` |

### 카카오톡 공유 웹훅 — `POST /webhooks/kakao-share` (`200`, `SHARE200_2`)

카카오 서버가 호출한다 (프론트는 호출하지 않는다). 선생님이 보낸 메시지가 채팅방에 전달되면 카카오가 보낸다. 프론트는 `Kakao.Share.sendDefault`에 `serverCallbackArgs: { shareId }`(공유 정보 생성 응답의 값)를 넣어야 한다. 넣지 않으면 웹훅이 오지 않는다.

```
Authorization: KakaoAK {대표 어드민 키}
Content-Type: application/json

{ "CHAT_TYPE": "DirectChat", "HASH_CHAT_ID": "…", "TEMPLATE_ID": 10000, "shareId": 501 }
```

- `Authorization`이 `KakaoAK {sudam.kakao.admin-key}`와 같아야 한다. 키 설정이 비어 있으면 모두 거절한다.
- `REQUESTED` · `DISMISSED`(먼저 연 공유 창에서 늦게 보낸 것) → `SENT` · `sent_via = WEBHOOK` · `sent_at` · `chat_type` · `hash_chat_id`.
- 이미 `SENT`면 상태 · `sent_via` · `sent_at`은 두고 채팅방 정보만 채운다. 카카오의 재전송(2xx가 아니면 최대 6회)에도 결과가 같다. 초대 수락 기록(`VIEWED`)은 바꾸지 않는다.
- 정산 리포트(`SETTLEMENT_REPORT`) 공유면 그 리포트도 `SENT`로 바꾸고 붙은 청구에 `notified_at`을 남긴다 (`POST /reports/{id}/send`와 같은 처리). 리포트가 없으면 공유 기록만 바꾼다. 그사이 코멘트 확인이 풀렸으면 `409 REPORT409_2`로 응답하고 공유 기록도 바꾸지 않는다. 시간 변경(`TIME_CHANGE`) 공유면 그 요청을 회차에 반영한다 (반영 API와 같은 검사, 걸리면 요청만 `CANCELED`이고 웹훅은 200). 청구 다시 안내는 바꾸지 않는다. 그건 확인 API가 한다.
- `shareId`가 없거나 기록이 없어도 200이다 (카카오가 재전송하지 않도록). `TEMPLATE_ID`는 저장하지 않는다.
- 카카오 콘솔 [앱] > [웹훅] > [카카오톡 공유 웹훅]에 **POST**로 등록한다 (GET이면 값이 쿼리스트링으로 와서 `shareId`가 비어 기록되지 않는다).

| 상황 | HTTP | code |
| --- | --- | --- |
| 본문이 없거나 깨진 JSON | 400 | `COMMON400` |
| `Authorization`이 없거나 어드민 키가 다름 · 서버 키 설정 없음 | 401 | `SHARE401_1` |
| 정산 리포트 공유인데 리포트의 코멘트 확인이 풀림 (카카오가 재전송해도 같은 결과) | 409 | `REPORT409_2` |

### 발송 기록 조회 — `GET /api/v1/shares?tab=` (`200`, `SHARE200_3`)

설정 > 발송 기록(T-21, 하이파이 3-1차 탭 버전)의 탭별 목록. 내 기록만, 최신순.

| 쿼리 | 필수 | 설명 |
| --- | --- | --- |
| `tab` | O | `SENT`(보냄) · `CONFIRMED`(확인함) · `NOT_SENT`(발송 전). 예약됨 탭은 예약 발송이 없어 부르지 않는다 |
| `page` · `size` | | 기본 0 · 20, `size` 최대 50 |

```json
{
  "items": [
    {
      "shareId": 501,
      "kind": "SETTLEMENT_REPORT",
      "tutoringId": 10,
      "studentName": "윤서아",
      "recipientRole": "PARENT",
      "recipientLabel": "MOTHER",
      "channel": "KAKAO_SHARE",
      "sharedAt": "2026-09-30T19:52:00"
    }
  ],
  "page": 0,
  "size": 20,
  "totalCount": 1,
  "hasNext": false
}
```

| 탭 | 들어가는 기록 | 정렬 · 시각 |
| --- | --- | --- |
| 보냄 | `SENT` 중 확인함이 아닌 것 | `sent_at` 최신순 |
| 확인함 | `SENT` 중 받는 사람이 확인한 것 + 초대 수락 기록(`VIEWED`) | `sent_at` 최신순 |
| 발송 전 | `REQUESTED` (`DISMISSED`는 어느 탭에도 없음) | `requested_at` 최신순, `sharedAt`도 이 값 |

- 확인함 판단: 정산 리포트 = 그 받는 사람의 리포트 열람(`settlement_report_views`), 초대 · 초대 다시 = 초대 수락(`AGREED`), 보강 = 학부모가 후보를 고르거나 다른 날짜를 요청함(후보를 다시 보내 `SENT`로 돌아가도, 그 공유 뒤에 다른 날짜를 요청했으면 확인함, #172). 근황 · 숙제 = 받는 사람이 그 회차 링크(`…/sessions/{sessionId}/lesson-update` · `/homework`)를 연 것(`link_shares.viewed_at`, #232). 연 뒤 다시 보낸 카톡은 다시 열어야 확인함이 되고, [보냈어요]보다 먼저 열었으면 보냄이 확인되는 순간 확인함이 된다. 시간 변경 · 일정 · 교육비 안내는 열람 기록이 없어 보냄에 남는다 (#134).
- `kind`의 화면 이름은 프론트가 정한다 (예: `SETTLEMENT_REPORT` → 정산 리포트 · 교육비 안내, `MAKEUP` → 보강 후보). 받는 사람 표시는 `studentName` + `recipientLabel` (윤서아 어머님).
- 삭제된 받는 사람 · 과외의 기록도 보여 준다 (발송 이력).

| 상황 | HTTP | code |
| --- | --- | --- |
| `tab` 없음 · 없는 값, `page` · `size` 범위 오류 (`result`에 필드별 메시지) | 400 | `COMMON400` |

---
