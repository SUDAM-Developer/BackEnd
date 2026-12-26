# API — 정산 리포트

> 공통 규칙 · 응답 형식 · 성공/에러 코드: [README](./README.md)

## 정산 리포트

### 정산 리포트 목록 조회 — `GET /api/v1/reports/deliveries` (`200`, `REPORT200_5`)

리포트 목록 화면(T-13). **내 과외**(삭제되지 않음, 종료 포함)의 리포트를 최근에 만든 순(`reportId` 큰 순)으로 돌려준다. 요청 파라미터 없음, 페이징 없음.

```json
{
  "items": [
    {
      "reportId": 22, "tutoringId": 4, "studentName": "박지후", "settlementMonth": "2026-09",
      "period": { "startDate": "2026-09-14", "endDate": "2026-09-30" },
      "status": "SENT", "sentAt": "2026-10-01T09:20:00", "viewedAt": "2026-10-01T21:05:00",
      "createdAt": "2026-09-30T21:00:00"
    },
    {
      "reportId": 21, "tutoringId": 3, "studentName": "윤서아", "settlementMonth": "2026-09",
      "period": { "startDate": "2026-09-01", "endDate": "2026-09-27" },
      "status": "GENERATED", "sentAt": null, "viewedAt": null, "createdAt": "2026-09-29T20:00:00"
    }
  ]
}
```

- `settlementMonth`: 정산 월(`YYYY-MM`). 사이클 첫 인정 회차의 월이다. 사이클은 직전 정산 순간에 열려 시작 시각이 앞 달일 수 있으므로 시작 시각이 아니라 첫 인정 회차를 기준으로 한다. 인정 회차가 없으면 사이클 시작월.
- `period`: 사이클 기간. 리포트 조회의 `period`와 같은 기준 · 모양(사이클 인정 회차의 첫 · 마지막 수업일, `{ startDate, endDate }`)이며 저장하지 않고 조회 때 계산한다. 인정 회차가 없는 사이클(데이터 이상)이면 `null`.
- `status`: 발송 확인(`POST /send`) 전 `GENERATED`, 후 `SENT` ("보냄" 표시). `sentAt`: 첫 발송 확인 시각, 보내지 않았으면 `null`.
- `viewedAt`: 학부모가 리포트 링크(`GET /api/v1/links/{token}/reports/{reportId}`)를 처음 연 시각(`settlement_report_views.first_viewed_at`). 학부모가 둘이면 먼저 연 시각. 아직 열지 않았으면 `null`.
- `createdAt`: 리포트를 만든 시각 (정산 시각).
- 리포트가 없으면 `items`는 `[]`.

### 정산 리포트 조회 — `GET /api/v1/reports/{reportId}` (`200`, `REPORT200_1`)

본인 과외의 리포트만. 네 영역(요약 · 진도 · 코멘트 · 교육비) 중 요약 · 진도를 돌려준다. 통계 · 진도는 정산 시점에 고정되고, `period`만 조회 때 인정 회차로 계산한다.

```json
{
  "reportId": 21,
  "status": "GENERATED",
  "studentName": "윤서아",
  "period": { "startDate": "2026-09-14", "endDate": "2026-09-30" },
  "stats": {
    "completedCount": 8, "targetCount": 8, "canceledCount": 0,
    "homeworkRate": 88, "prevHomeworkRate": 75,
    "understanding": { "high": 5, "medium": 3, "low": 0 }
  },
  "progress": [
    { "textbookName": "수능특강 영어", "startLabel": "3강", "endLabel": "9강", "textbookStatus": "ACTIVE" },
    { "textbookName": "Grammar Zone 기본", "startLabel": "Unit 12", "endLabel": "Unit 20", "textbookStatus": "ACTIVE" }
  ],
  "understandingLevel": "HIGH",
  "parents": [ { "participantId": 12, "label": "MOTHER" } ]
}
```

- `status`: 발송 확인(`POST /send`) 전 `GENERATED`, 후 `SENT`. `textbookStatus`: 교재 추가 · 종료 기능 전까지 `ACTIVE`.
- `period`: 사이클 인정 회차의 첫 · 마지막 수업일. `canceledCount`: 그 기간의 휴강 수.
- `homeworkRate`: (DONE + PARTIAL × 0.5) ÷ 지난 숙제 결과가 있는 기록 수, % 반올림. 결과가 없으면 `null`. `prevHomeworkRate`: 직전 사이클 리포트 값, 없으면 `null`.
- `understandingLevel`: 이해도 수준 `HIGH` / `MEDIUM` / `LOW`. `understanding` 횟수로 조회 때 계산한다. 상 3 · 중 2 · 하 1점 가중평균이 2.5 이상이면 `HIGH`, 1.5 이상이면 `MEDIUM`, 그 아래 `LOW`. 이해도 기록이 0건이면 `null`.
- `parents`: 카톡 공유를 받을 수 있는 학부모(삭제되지 않았고 링크 토큰이 있음, 등록 순). `participantId`를 공유 정보 생성(`POST /shares`)의 받는 사람으로 쓴다. `label`은 `MOTHER` 어머님 / `FATHER` 아버님 / `GUARDIAN` 보호자님. 학부모 링크 화면(`/links/...`)에서는 `[]`.
- `progress`: 교재 ID 순, 사이클 첫 회차 시작 ~ 마지막 회차 끝 진도. 라벨 `Unit 12` · `Chapter 3` · `3단원` · `45p` · `3회`, 직접 입력 단위는 숫자 + 단위(`9강`). 진도 기록이 없는 교재는 빠진다.

에러: `reportId`가 숫자가 아님 `COMMON400` / 없거나 남의 리포트 `REPORT404_1`.

### 코멘트 조회 — `GET /api/v1/reports/{reportId}/comment` (`200`, `REPORT200_2`)

본인 과외의 리포트만. 리포트 네 영역 중 코멘트.

```json
{
  "comment": "9월에는 장문 독해에서 큰 변화가 있었습니다. …",
  "commentSource": "AI_DRAFT",
  "reviewed": false,
  "aiStatus": "DONE",
  "softenedSentences": [
    { "original": "관계사에서 자주 틀림", "softened": "문법은 관계사 단원에서 실수가 잦았지만 …" }
  ],
  "memoCount": 3,
  "recordChanged": false
}
```

- `comment` · `commentSource`: 코멘트가 아직 없으면 둘 다 `null`. `commentSource`는 `AI_DRAFT`(AI 초안 그대로, 'AI 초안' 배지) · `AI_EDITED`(AI 초안을 고침) · `TEACHER`(AI 초안 없이 직접 씀).
- `reviewed`: 선생님이 코멘트를 확인했는지. `false`면 발송할 수 없다. AI 초안이 새로 들어오면 `false`로 돌아간다.
- `aiStatus`: AI 초안 생성 상태.
    - `PENDING` 생성 중 → 코멘트 칸 스켈레톤. 마지막 변경에서 1분이 지나도 `PENDING`이면 멈춘 생성으로 보고 `FAILED`로 응답한다.
    - `DONE` 완료 · `FAILED` 실패 → 빈칸 + 직접 작성 안내 · `SKIPPED` 기록이 부족해(관찰 메모 0건 + 진도 없음) 만들지 않음 → `FAILED`와 같은 화면.
- `softenedSentences`: AI가 부드럽게 바꾼 문장 `[{ original: 관찰 메모의 해당 부분, softened: 초안 문장 }]`. 선생님만 본다. 없으면 `[]`. 관찰 메모가 하나도 없는 사이클이면 항상 `[]`. `original`의 학생 이름은 '학생'으로 가려져 있다.
- `memoCount`: 이 사이클 인정 회차 기록의 관찰 메모 수(공백 제외). `0`이면 '짧은 초안 + 안내'.
- `recordChanged`: `true`면 '기록이 바뀌었어요' + [초안 다시 만들기]. 발송 전이고 사이클 기록의 가장 늦은 수정 시각이 마지막 초안 생성 시각보다 늦을 때. 초안을 만든 적 없거나(시드 포함) 보낸 리포트는 항상 `false`.

에러: 없거나 남의 리포트 `REPORT404_1`.

**AI 초안 자동 생성** — 정산으로 리포트가 생기면 기록 저장이 커밋된 뒤 비동기로 초안을 만든다(기록 저장 응답은 기다리지 않음). 그동안 `aiStatus`는 `PENDING`이라 프론트는 코멘트 조회를 다시 불러 결과를 확인한다. 기록이 부족하면 처음부터 `SKIPPED`. 생성 중에 선생님이 코멘트를 먼저 저장하면 AI 결과는 버린다. 학생 이름 · 연락처는 AI에 보내지 않는다.

### 코멘트 저장 · 확인 — `PUT /api/v1/reports/{reportId}/comment` (`200`, `REPORT200_3`)

코멘트를 저장하고 확인 처리한다. 출처는 AI 초안 원본과 비교해 정한다: 초안 그대로면 `AI_DRAFT`, 다르면 `AI_EDITED`, AI 초안이 없었으면 `TEACHER`. 응답은 코멘트 조회와 같다.

- [코멘트를 확인했어요]만 누를 때도 이 API를 부른다. 이때 `text`는 화면의 글을 **손대지 않고**(앞뒤 공백 · 줄바꿈 포함) 보낸다. 글자가 하나라도 다르면 `AI_EDITED`가 된다.

```json
{ "text": "이번 달 서아는 …" }
```

| 필드 | 타입 | 필수 | 제약 |
| --- | --- | --- | --- |
| `text` | String | O | 공백 불가, 1000자 이하 |

| 상황 | HTTP | code |
| --- | --- | --- |
| `text` 공백 · 1000자 초과 (`result.text`에 메시지) | 400 | `COMMON400` |
| 없거나 남의 리포트 | 404 | `REPORT404_1` |
| 이미 보낸 리포트 (발송 후 내용 고정) | 409 | `REPORT409_1` |

### 코멘트 초안 다시 만들기 — `POST /api/v1/reports/{reportId}/comment/draft` (`200`, `REPORT200_7`)

T-14 [초안 다시 만들기]. 지금 기록으로 AI 초안을 새로 만들어 코멘트를 덮어쓴다. 요청 본문 없음. 응답은 코멘트 조회와 같다.

- 동기 API라 최대 약 25초 걸린다. 그동안 버튼을 잠그고 로딩을 보여 준다 (코멘트 칸 스켈레톤은 자동 생성 중에만).
- 성공: 출처 `AI_DRAFT`, `reviewed: false`(다시 확인해야 발송), `recordChanged: false`. 선생님이 고친 내용은 사라진다.
- 기록이 여전히 부족하면(관찰 메모 0건 + 진도 없음) AI를 부르지 않고 코멘트는 그대로, `aiStatus: SKIPPED`.
- 생성 중(`PENDING`)에도 부를 수 있다 (멈춘 생성에서 빠져나오는 길). 동시에 두 번 부르면 나중에 끝난 초안이 남는다.

| 상황 | HTTP | code |
| --- | --- | --- |
| 없거나 남의 리포트 | 404 | `REPORT404_1` |
| 이미 보낸 리포트 | 409 | `REPORT409_1` |
| AI 실패 · 시간 초과 · 응답 해석 실패 (리포트는 그대로) | 503 | `AI503_1` |

### 발송 확인 — `POST /api/v1/reports/{reportId}/send` (`200`, `REPORT200_4`)

프론트가 카카오톡 공유 창을 띄운 **뒤** 호출한다. 리포트를 `SENT`로 바꾸고 발송 방법은 `KAKAO_SHARE`로 남긴다. 요청 본문 없음. 같은 리포트로 만든 REQUESTED 공유(`POST /shares`, `SETTLEMENT_REPORT`)도 함께 `SENT`(`sent_via: MANUAL`)로 바꾼다. 리포트에 붙은 취소 안 된 청구가 있으면 그 청구 행을 잠그고 `notified_at`(첫 안내 시각)을 남긴다(이미 있으면 유지). 카카오 공유 웹훅이 오면 이 API를 부르지 않아도 `SENT`가 된다 (`share.md`의 '카카오톡 공유 웹훅').

```json
{ "reportId": 21, "status": "SENT", "sentAt": "2026-10-01T09:20:00" }
```

- 이미 `SENT`면 성공으로 응답하고 `sentAt`은 첫 발송 시각 그대로 (공유를 다시 한 경우).

| 상황 | HTTP | code |
| --- | --- | --- |
| 없거나 남의 리포트 | 404 | `REPORT404_1` |
| 코멘트 확인 전 (`reviewed: false`, AI 초안을 다시 만들었거나 기록 수정으로 확인이 해제된 경우 포함) | 409 | `REPORT409_2` |

---
