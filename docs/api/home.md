# API — 홈

> 공통 규칙 · 응답 형식 · 성공/에러 코드: [README](./README.md)

T-09 홈 '할 일' 카드(3.2.1). 4줄(미기록 수업 · 안 보낸 카톡 · 발송 대기 정산 리포트 · 미입금)의 건수를 저장하지 않고 조회할 때 센다.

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
  "unpaidInvoiceCount": 1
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

- 미기록 수업: 수업 중 과외의 최근 7일(오늘 포함) 정규 회차 중 기록 · 휴강하지 않은 것. 정산이 끝난 날짜는 빼고 보강은 세지 않는다 (일정 탭 daily `action` `RECORD`와 같은 기준). 오늘 수업은 시각과 관계없이 기록 전이면 센다.
- 안 보낸 카톡: `REQUESTED` 공유 (발송 기록 '발송 전' 탭과 같은 기준). [보냈어요]나 웹훅으로 `SENT`가 되면 빠진다.
- `oldestUnsentShare`: 공유 창을 연 시각이 가장 이른 것. 이 값으로 `POST /api/v1/shares`를 다시 호출하면 공유 창을 열 수 있다.
- 발송 대기 정산 리포트: `GENERATED` 리포트. 종료 과외 포함, 삭제 과외 제외 (리포트 탭과 같은 범위).
- 미입금: `PENDING` · `PARTIAL` · `CONFIRM_REQUESTED` 청구. 종료 과외(마지막 정산) 포함, 삭제 과외 제외.
- 줄을 눌렀을 때의 이동은 프론트가 정한다.
