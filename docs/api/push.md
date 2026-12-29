# API — 웹 푸시

> 공통 규칙 · 응답 형식 · 성공/에러 코드: [README](./README.md)

선생님 기기의 FCM 웹 푸시 토큰을 저장 · 해제한다 (#161, 8.2.1). 토큰은 프론트가 Firebase JS SDK `getToken()`으로 받은 **FCM 등록 토큰**이다. 저장된 토큰으로 서버가 푸시를 보낸다.

| 메서드 | 경로 | 코드 | 설명 |
| --- | --- | --- | --- |
| `POST` | `/api/v1/push-tokens` | `PUSH200_1` | 이 기기의 푸시 토큰 저장 |
| `DELETE` | `/api/v1/push-tokens` | `PUSH200_2` | 이 기기의 푸시 토큰 해제 |

## 요청 (두 API 공통)

```json
{ "token": "fcm-registration-token" }
```

| 필드 | 제약 | 설명 |
| --- | --- | --- |
| `token` | 필수, 공백 불가, 최대 255자 | FCM 등록 토큰 |

응답 `result`는 `null`.

- 저장 (T-28 [추가했어요 · 알림 허용하기]): 같은 토큰이 내 것으로 있으면 등록 시각(`last_seen_at`)만 갱신하고, 해제했던 토큰이면 다시 켠다. 없으면 새로 만든다. 같은 토큰으로 살아 있는 **다른 계정** 행은 해제한다 (FCM 토큰은 브라우저 단위라, 같은 브라우저에서 계정을 바꾸면 이전 계정 알림이 이 기기로 오지 않게). 연달아 호출해도 행은 하나다(사용자 행 잠금 + UNIQUE(user_id, token)). `platform`은 요청에 받지 않고 `WEB`으로 저장한다. 토큰은 바뀔 수 있으니 앱을 열 때마다 다시 호출해도 된다.
- 해제 (T-18 · T-28 [알림 끄기]): 내 토큰 중 이 토큰 한 건만 해제한다 (행은 지우지 않고 `revoked_at`). 다른 기기의 알림은 유지된다. 없거나 이미 해제된 토큰이어도 `200` (멱등).

에러: `token` 누락 · 공백 · 255자 초과 `COMMON400`, `result`는 `{ "token": "푸시 토큰을 보내 주세요." }` 형식.

## 발송 (서버 내부)

- `PushSendService.send(userId, title, body, url)`가 해제되지 않은 토큰 전체에 FCM notification 메시지로 보낸다. 이벤트 알림(#162, `PushNotificationService` · `PaymentPushListener`) · 스케줄 알림(#163, `PushReminderScheduler`: 기록 알림 5분마다 · 미입금 알림 · 리포트 미발송 재알림 매일 09:00)이 부른다.
- 메시지 `data.url`에 알림을 누르면 열 앱 화면 경로를 넣는다. 프론트 서비스 워커는 허용 경로만 열고 나머지는 `/home`이다.

  | 알림 | `data.url` |
  | --- | --- |
  | 초대 수락(학부모 · 학생) · 보강 다른 날짜 요청 | `/student/{tutoringId}` |
  | 보강 선택 · 기록 알림 | `/schedule` |
  | 입금했어요 · 미입금 알림 | `/income` |
  | 리포트 미발송 재알림 | `/report/{reportId}` |
  | 결제 승인 (소개서 · 커리큘럼 이용권 · 구독) | `/introduction` · `/curriculum` · `/home` |

- FCM이 `UNREGISTERED` · `INVALID_ARGUMENT`로 답한 토큰은 해제한다. 그 밖의 실패는 로그만 남기고 재시도하지 않으며, 발송 실패가 알림을 부른 쪽 요청을 깨지 않는다.
- `FCM_CREDENTIALS_BASE64`가 비어 있으면 기동은 되고 발송만 건너뛴다.
- 회원 탈퇴하면 그 계정의 토큰 행을 모두 지운다 ([user.md](./user.md) '회원 탈퇴'). 로그아웃은 토큰을 건드리지 않는다.
- 설정 조회의 `notification.pushEnabled`는 해제되지 않은 토큰이 하나라도 있으면 `true`다 (#186, [user.md](./user.md)).
