# API — 학부모 링크

> 공통 규칙 · 응답 형식 · 성공/에러 코드: [README](./README.md)

## 학부모 링크

학부모가 카카오톡 메시지의 링크로 여는 화면용 API. **로그인 없이** 경로의 참여자 링크 토큰(`participants.link_token`)으로 본인을 확인한다 (`SecurityConfig.allowUris`의 `/api/v1/links/**`). `Authorization` 헤더를 보내지 않는다.

링크 확인 (ERD 9.1.1): 토큰으로 참여자 조회 → 삭제된 참여자 · 삭제된 과외 · 만료(`link_expires_at` 지남, 진행 중 과외는 만료 없음) · 학부모가 아님이면 모두 `PARTICIPANT404_1`. 어느 경우인지 구분해 알려 주지 않는다. 없는 토큰 반복 요청 제한은 아직 없다.

첫 입장 초대 수락 (#77): 학부모 링크 조회 API가 처음 호출되면 초대 수락으로 본다 (Hi-fi L-07 '링크를 연 순간 초대 수락'). 별도 엔드포인트 · 응답 필드는 없다. `notification_consent`가 `PENDING`일 때만 `AGREED`(+ `notification_consent_at`)로 바꾸고, 그때만 `link_shares`에 초대 수락 기록 1건(`kind = INVITE_ACCEPTED`, `channel = LINK_PAGE`, `status = VIEWED`, `sent_via = SYSTEM`)을 남긴다. 이미 `AGREED` · `REJECTED`면 바꾸지 않고, 동시에 열려도 기록은 1건이다. 조회가 실패(404)하면 수락도 남지 않는다. 지금은 리포트 열기에서만 처리하고, 수업 계획서 · 과외 안내(L-07) 조회 API도 같은 처리(`ParticipantLinkService.acceptInvite`)를 호출한다.

### 학부모 정산 리포트 열기 — `GET /api/v1/links/{token}/reports/{reportId}` (`200`, `REPORT200_6`)

그 학부모 과외의 **보낸(SENT)** 리포트만 열린다. 처음 열면 `settlement_report_views`에 첫 열람 시각을 남겨 선생님 리포트 목록의 `viewedAt`에 나타난다. 다시 열어도 첫 열람 시각은 바뀌지 않는다. 학부모가 링크를 처음 연 것이면 위 '첫 입장 초대 수락'도 함께 처리한다.

```json
{
  "report": { "reportId": 21, "status": "SENT", "studentName": "윤서아", "period": { … }, "stats": { … }, "progress": [ … ], "understandingLevel": "MEDIUM", "parents": [] },
  "comment": "이번 달 서아는 …",
  "invoice": { "invoiceId": 2, "paymentTiming": "PREPAID", "settlementSessionCnt": 8, "amount": 360000, "recognizedCount": 8,
               "bankCode": "004", "bankName": "국민은행", "accountLast4": "1492", "accountHolder": "한서윤", … },
  "teacherName": "한서윤",
  "sentAt": "2026-10-01T09:20:00"
}
```

- `report`: 선생님 `GET /reports/{reportId}`와 같은 형식이고 `parents`는 `[]`.
- `invoice`: 리포트와 함께 보낸 교육비 안내(취소되지 않은 청구). 선생님 `GET /reports/{reportId}/invoice`와 같은 형식이다. 리포트 화면이라 계좌번호는 **끝 4자리만** 담는다(ERD: 전체 번호는 학부모 교육비 화면의 [계좌 복사]에만). 함께 보낸 청구가 없으면 `null`.
- 응답은 DTO로만 만든다. 코멘트 출처 · 확인 시각 · 발송 방법 같은 선생님용 값은 담지 않는다.

| 상황 | HTTP | code |
| --- | --- | --- |
| `reportId`가 숫자가 아님 | 400 | `COMMON400` |
| 링크가 없거나 만료 · 폐기, 삭제된 참여자 · 과외, 학부모가 아님 | 404 | `PARTICIPANT404_1` |
| 리포트가 없음 · 다른 과외의 리포트 · 아직 보내지 않음 | 404 | `REPORT404_1` |

---
