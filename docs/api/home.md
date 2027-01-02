# API — 홈

> 공통 규칙 · 응답 형식 · 성공/에러 코드: [README](./README.md)

T-09 홈 '할 일' 카드(3.2.1). 5줄(미기록 수업 · 안 보낸 카톡 · 발송 대기 정산 리포트 · 미입금 · 보강 답변 확인)의 건수를 저장하지 않고 조회할 때 센다.

| 메서드 | 경로 | 코드 | 설명 |
| --- | --- | --- | --- |
| `GET` | `/api/v1/home/todos` | `HOME200_1` | 홈 할 일 건수 |

## 홈 할 일

요청 값은 없다. 로그인한 선생님의 데이터만 센다.

```json
{
  "unrecordedSessionCount": 1,
  "unsentShareCount": 2,
  "oldestUnsentShare": { "shareId": 501, "kind": "LESSON_UPDATE", "sourceId": 88, "participantId": 12 },
  "reportToSendCount": 0,
  "unpaidInvoiceCount": 1,
  "makeupReplyCount": 2,
  "oldestMakeupReply": { "makeupRequestId": 900, "tutoringId": 10 }
}
```

| 필드 | 설명 |
| --- | --- |
| `unrecordedSessionCount` | 미기록 수업 |
| `unsentShareCount` | 안 보낸 카톡 |
| `oldestUnsentShare` | 가장 오래된 안 보낸 카톡. 0건이면 `null` |
| `oldestUnsentShare.shareId` | 공유 기록 ID |
| `oldestUnsentShare.kind` | 공유 종류 |
| `oldestUnsentShare.sourceId` | 원인 데이터 ID. 초대는 `null` |
| `oldestUnsentShare.participantId` | 받는 사람 참여자 ID. 상담 단계 수업 계획서는 `null` |
| `reportToSendCount` | 발송 대기 정산 리포트 |
| `unpaidInvoiceCount` | 미입금 |
| `makeupReplyCount` | 보강 답변 확인 (#190) |
| `oldestMakeupReply` | 지금 후보를 보낸 시각이 가장 이른 보강 답변 확인 건. 0건이면 `null` |
| `oldestMakeupReply.makeupRequestId` | 보강 요청 ID. 줄을 누르면 이 건의 후보 시트(T-12)를 연다 |
| `oldestMakeupReply.tutoringId` | 과외 ID. 후보 다시 보내기 경로(`PUT /tutorings/{tutoringId}/makeup-requests/{id}/candidates`)에 쓴다 |

- 미기록 수업: 수업 중 과외의 최근 7일(오늘 포함) 정규 회차 중 기록 · 휴강하지 않은 것. 오늘 회차는 끝 시각이 지난 뒤부터 센다. 정산이 끝난 날짜는 빼고 보강은 세지 않는다 (일정 탭 daily `action` `RECORD`와 같은 기준). 오늘 수업은 시각과 관계없이 기록 전이면 센다.
- 안 보낸 카톡: `REQUESTED` 공유 (발송 기록 '발송 전' 탭과 같은 기준). [보냈어요]나 웹훅으로 `SENT`가 되면 빠진다. 선불 과외는 만들 때 학부모마다 첫 교육비 안내(`FIRST_INVOICE`)가 여기에 잡힌다.
- `oldestUnsentShare`: 공유 창을 연 시각이 가장 이른 것. 이 값으로 `POST /api/v1/shares`를 다시 호출하면 공유 창을 열 수 있다.
- 발송 대기 정산 리포트: `GENERATED` 리포트. 종료 과외 포함, 삭제 과외 제외 (리포트 탭과 같은 범위).
- 미입금: `PENDING` · `PARTIAL` · `CONFIRM_REQUESTED` 청구. 종료 과외(마지막 정산) 포함, 삭제 과외 제외.
- 보강 답변 확인: 선생님이 후보를 다시 보낼 보강 요청. 저장하지 않고 조회할 때 계산한다. 삭제 과외 제외.
  - 학부모가 [다른 날짜 요청]을 누른 요청 (`OTHER_DATE_REQUESTED`)
  - 선택 대기(`SENT`)인데 후보가 모두 지난 요청 (시작 시각 기준)
  - 선택 대기인데 지금 후보로 보낸 보강 카톡이 48시간 지나도 답이 없는 요청. 기준은 `candidates_sent_at` 이후에 보낸(`SENT`) 보강 카톡의 마지막 `link_shares.sent_at`이다. 카톡을 다시 보내면 그때부터 다시 세고, 아직 보내지 않은 카톡은 '안 보낸 카톡'에서 센다.
  - 후보를 다시 보내면(`SENT`로 돌아가고 새 카톡 전) 빠지고, 학부모가 날짜를 고르면(`SELECTED`) 빠진다. 보강 확정은 웹 푸시 · 일정 탭으로 알리므로 이 줄에 넣지 않는다.
  - 이 줄에 잡히는 요청과 후보 다시 보내기를 허용하는 요청은 같은 판단(`MakeupRequest.needsReplyCheckAt`)을 쓴다.
- 줄을 눌렀을 때의 이동은 프론트가 정한다.
