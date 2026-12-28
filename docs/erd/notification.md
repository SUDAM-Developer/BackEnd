# ERD — 알림

> 공통 규칙 · 테이블 목록 · 관계도: [README](./README.md)

## 8. 알림 도메인

학부모 · 학생 메시지는 선생님의 카톡 보내기 + 공유 웹훅 기록(link_shares)이에요. 서버가 직접 보내는 건 선생님 웹 푸시(UT 이후)뿐이에요.

### link_shares (공유 기록)

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `id` | BIGINT UNSIGNED | PK | serverCallbackArgs의 발송 ID |
| `teacher_id` | BIGINT UNSIGNED | NOT NULL, FK → teacher_profiles | 보낸 선생님 |
| `tutoring_id` | BIGINT UNSIGNED | NULL, FK → tutorings | 상담 단계 수업 계획서는 NULL |
| `participant_id` | BIGINT UNSIGNED | NULL, FK → participants | 받을 참여자. 상담 단계 수업 계획서는 NULL |
| `kind` | VARCHAR(30) | NOT NULL | INVITE(과외 초대) · INVITE_RESEND(과외 초대 다시) · LESSON_PLAN · FIRST_INVOICE · LESSON_UPDATE(오늘 근황) · HOMEWORK · MAKEUP(보강 날짜 선택) · TIME_CHANGE(수업 시간 변경) · EVENT_SHARE(일정 공유) · SETTLEMENT_REPORT(정산 리포트 · 교육비 안내) · PAYMENT_RESEND(입금 안내 다시) · INVITE_ACCEPTED(초대 수락) |
| `channel` | ENUM(‘KAKAO_SHARE’,‘LINK_PAGE’,‘APP’) | NOT NULL, DEFAULT ‘KAKAO_SHARE’ | 카톡 공유 / 링크 화면(카톡 없이 링크에만 보임, 일정 공유) / 앱 (P1) |
| `source_type` | VARCHAR(30) | NULL | SESSION, MAKEUP_REQUEST, REPORT, INVOICE, CURRICULUM, TIME_CHANGE, TEACHER_EVENT. 초대는 NULL |
| `source_id` | BIGINT UNSIGNED | NULL | 원인 데이터 id |
| `status` | ENUM(‘REQUESTED’,‘SENT’,‘VIEWED’,‘DISMISSED’) | NOT NULL, DEFAULT ‘REQUESTED’ | 공유 창 열림(목록에 안 보임) / 보냄 / 열람(초대 수락) / 보내지 않기 |
| `sent_via` | ENUM(‘WEBHOOK’,‘MANUAL’,‘SYSTEM’) | NULL | 웹훅 / 선생님 [보냈어요] / 서버 기록(일정 공유 · 초대 수락) |
| `chat_type` | VARCHAR(20) | NULL | 웹훅 CHAT_TYPE |
| `hash_chat_id` | VARCHAR(100) | NULL | 웹훅 HASH_CHAT_ID |
| `requested_at` | DATETIME | NOT NULL |  |
| `sent_at` | DATETIME | NULL |  |
| `viewed_at` | DATETIME | NULL | 받는 사람이 이 공유의 링크를 처음 연 시각 (#232, V21). 지금은 LESSON_UPDATE · HOMEWORK만 남겨요 |
- 제약: INDEX(tutoring_id, kind, requested_at), INDEX(source_type, source_id), INDEX(teacher_id, status, sent_at).
- 발송 기록(1.2.4, 탭)은 보냄 = SENT 중 확인 안 한 것 / 확인함 = SENT 중 받는 사람이 확인한 것 + VIEWED / 발송 전 = REQUESTED. DISMISSED는 어느 탭에도 없다. REQUESTED는 홈 할 일 ‘안 보낸 카톡’(3.2.1)에도 쓴다.
- 같은 종류(kind) · 같은 원인(source_type · source_id) · 같은 참여자로 새 REQUESTED가 생기면 이전 REQUESTED는 DISMISSED로 바꿔요. 공유 창을 여러 번 열어도 할 일에는 1건만 보여요. 같은 회차로 보낸 근황(LESSON_UPDATE)과 숙제(HOMEWORK)는 종류가 달라 서로 정리하지 않아요. 초대(INVITE · INVITE_RESEND)처럼 원인이 NULL이면 NULL끼리 같은 원인으로 봐요.
- 후속 처리 (웹훅과 선생님 보냈어요 모두 같음, REQUESTED → SENT로 바뀐 경우에만): SETTLEMENT_REPORT → 리포트 발송 완료, FIRST_INVOICE · PAYMENT_RESEND → invoices.notified_at · renotified_at, TIME_CHANGE → session_time_changes 적용, MAKEUP → 보강 요청 발송 확인.
- 구현 메모 (#47, UT): 엔티티 `LinkShare`, `POST /api/v1/shares`가 `SETTLEMENT_REPORT` · `PAYMENT_RESEND` · `LESSON_UPDATE` · `HOMEWORK`(#68, source_type = SESSION) · `INVITE` · `INVITE_RESEND`(#78, source_type · source_id = NULL) · `FIRST_INVOICE`(#78, source_type = INVOICE, 첫 청구만) · `MAKEUP`(#93, source_type = MAKEUP_REQUEST)만 REQUESTED로 만들어요. 웹훅 전이라 방향이 반대예요: 선생님 확인 API(리포트 `POST /reports/{id}/send`, 입금 안내 `POST /invoices/{id}/renotifications`)가 원인 데이터를 먼저 바꾸고, 같은 트랜잭션에서 그 원인 · 종류의 REQUESTED를 SENT(sent_via = MANUAL)로 바꿔요. 공유 창 없이 확인만 눌러도 원인 데이터는 바뀌어요. chat_type · hash_chat_id는 웹훅과 함께 채워요. 시드 리셋은 이 테이블을 가장 먼저 지워요.
- 구현 메모 (#77): 초대 수락은 공유 창 없이 서버가 바로 남겨요. `LinkShare.inviteAccepted` = kind INVITE_ACCEPTED, channel LINK_PAGE, status VIEWED, sent_via SYSTEM, requested_at · sent_at = 수락 시각, source_type · source_id NULL.
- 구현 메모 (#121): [보냈어요] `POST /api/v1/shares/{shareId}/sent`가 `shareId` 한 건을 REQUESTED → SENT(sent_via = MANUAL)로 바꿔요 (`LinkShare.markSentByTeacher`). 대상은 INVITE · INVITE_RESEND · FIRST_INVOICE · LESSON_UPDATE · HOMEWORK · MAKEUP. 원인 데이터의 확인 API가 있는 종류(SETTLEMENT_REPORT · PAYMENT_RESEND · TIME_CHANGE)는 기존대로 `LinkShareRecorder`가 처리해요. 위 '후속 처리' 중 FIRST_INVOICE → notified_at은 #188에서 [보냈어요] 때 공유의 sent_at으로 남겨요 (이미 있으면 유지).
- 구현 메모 (#122): 웹훅 `POST /webhooks/kakao-share`가 serverCallbackArgs의 `shareId` 기록을 SENT(sent_via = WEBHOOK)로 바꾸고 chat_type · hash_chat_id를 채워요 (`LinkShare.markSentByWebhook`). 종류는 따지지 않고, DISMISSED도 실제로 전달됐으니 SENT로 바꿔요. 이미 SENT면 채팅방 정보만 채워요. 위 '후속 처리'(리포트 발송 완료 · notified_at · 시간 변경 적용)는 웹훅에서 하지 않고 기존 확인 API가 해요.
- 구현 메모 (#123): `GET /api/v1/shares?tab=`. 탭별 조회는 `LinkShareRepository.findSentHistory` · `findConfirmedHistory` · `findNotSentHistory`이고, 확인함 판단은 상수 `CONFIRMED` 하나(리포트 열람 · 초대 수락 · 보강 답변 · 근황과 숙제 열람)를 보냄(not) · 확인함 쿼리가 함께 써요. 시간 변경 · 일정 · 교육비의 열람 기록은 #134.
- 구현 메모 (#232, V21): 근황 · 숙제 링크를 열면 `LinkShareRecorder.markSessionViewed`가 그 회차 · 종류 · 참여자의 REQUESTED · SENT 중 `viewed_at`이 NULL인 행에 시각을 남겨요. status는 바꾸지 않아요. 다시 보내면 새 행이라 다시 열어야 확인함이 돼요. V21 전에 연 것은 알 수 없어 보냄에 남아요.

### notification_jobs (선생님 알림 작업)

`UT 이후`

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `id` | BIGINT UNSIGNED | PK |  |
| `idempotency_key` | VARCHAR(150) | UNIQUE | 이벤트 ID + 알림 종류 |
| `teacher_id` | BIGINT UNSIGNED | NOT NULL, FK → teacher_profiles |  |
| `tutoring_id` | BIGINT UNSIGNED | NULL, FK → tutorings |  |
| `kind` | VARCHAR(40) | NOT NULL | 아래 목록 |
| `source_type / source_id` | VARCHAR(30) / BIGINT UNSIGNED | NULL |  |
| `status` | ENUM(‘PENDING’,‘SENDING’,‘SUCCEEDED’,‘RETRYING’,‘FAILED’) | NOT NULL, DEFAULT ‘PENDING’ |  |
| `payload` | JSON | NOT NULL | {title, body, url} |
| `scheduled_at` | DATETIME | NOT NULL | 선생님 웹 푸시는 바로 발송 (발송 시간 제한 8.1.4는 학부모 자동 발송용, P1) |
| `next_retry_at` | DATETIME | NULL | 실패 5분 후 |
| `locked_at` | DATETIME | NULL | 워커가 집은 시각 |
| `failure_reason` | VARCHAR(255) | NULL |  |
| `sent_at` | DATETIME | NULL |  |
| `created_at` | DATETIME | NOT NULL |  |
- 제약: INDEX(status, scheduled_at), INDEX(teacher_id, created_at).
- 알림 종류 (8.2.3): RECORD_REMINDER 기록 알림, INVITE_ACCEPTED 초대 수락, PAYMENT_CONFIRM_REQUESTED 학부모 [입금했어요], MAKEUP_SELECTED 보강 날짜 선택, MAKEUP_OTHER_DATE_REQUESTED 다른 날짜 요청, SETTLEMENT_READY 정산 준비됨, SETTLEMENT_UNSENT 리포트 2일 미발송, UNPAID_REMINDER 미입금 알림(전날 09:00), RECORD_OVERDUE 3일 미기록, PAYMENT_APPROVED 수담 입금 승인(묶음 · 이용권 · 구독 문구 다름), PAYMENT_REJECTED 반려, SUBSCRIPTION_DUE 구독료 안내(결제일 3일 전), SUBSCRIPTION_OVERDUE 구독료 미입금(결제일 당일), TEST 미리 받아보기.
- 여러 건이 동시에 승인되면 문구를 ’ · ’로 이어 한 번에 보내요 (8.2.3). 기록 알림 스케줄러는 예정 회차 계산기로 끝난 수업을 찾아요.

### notification_attempts (발송 시도)

`UT 이후`

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `id` | BIGINT UNSIGNED | PK |  |
| `job_id` | BIGINT UNSIGNED | FK → notification_jobs |  |
| `attempt_no` | TINYINT UNSIGNED | NOT NULL | 1부터 |
| `push_token_id` | BIGINT UNSIGNED | FK → push_tokens | 기기 토큰마다 1행 |
| `result` | ENUM(‘SUCCESS’,‘FAILURE’) | NOT NULL |  |
| `error_code` | VARCHAR(50) | NULL | FCM 오류 코드 |
| `attempted_at` | DATETIME | NOT NULL |  |
- 제약: UNIQUE(job_id, attempt_no).

### push_tokens (선생님 푸시 토큰)

`UT 이후`

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `id` | BIGINT UNSIGNED | PK |  |
| `user_id` | BIGINT UNSIGNED | NOT NULL, FK → users | 선생님 계정 |
| `token` | VARCHAR(255) | NOT NULL | FCM 등록 토큰 |
| `platform` | ENUM(‘WEB’,‘IOS’,‘ANDROID’) | NOT NULL | 웹 베타는 WEB |
| `last_seen_at` | DATETIME | NOT NULL | 재등록 시 갱신 |
| `revoked_at` | DATETIME | NULL | 무효 처리. 행은 삭제하지 않음 (회원 탈퇴 때만 행을 삭제) |
| `created_at` | DATETIME | NOT NULL |  |
| `updated_at` | DATETIME | NOT NULL | BaseTimeEntity |
- 제약: INDEX(user_id, revoked_at), INDEX(token).
- 구현 메모 (#161, V14): 엔티티 `PushToken`, API `POST` · `DELETE /api/v1/push-tokens` ([API 명세](../api/push.md)). token은 UNIQUE가 아니라 (user_id, token)으로 찾는다. 같은 브라우저에서 다른 계정이 같은 토큰을 등록하면 두 계정 모두 그 기기로 받는다. 해제는 요청한 토큰 한 건만 `revoked_at`을 채운다. 발송(`PushSendService`)은 해제되지 않은 토큰에 FCM으로 바로 보내고, FCM이 UNREGISTERED · INVALID_ARGUMENT로 답한 토큰은 해제한다. notification_jobs · notification_attempts 없이 재시도하지 않는다.
- 구현 메모 (#162): 이벤트 알림 문구는 `PushNotificationService`(제목 '수담', url 없음). 초대 수락(`ParticipantLinkService.acceptInvite`, 첫 수락 1회) · [입금했어요](`ParentInvoiceService.requestConfirm`) · 보강 선택 · 다른 날짜 요청(`ParentMakeupService.answer`, 다른 날짜는 처음 요청할 때만)은 서비스가 상태를 바꾼 뒤 트랜잭션 안에서 바로 부른다. 결제 승인은 `PaymentPushListener`가 `PaymentRequestProcessedEvent`를 AFTER_COMMIT으로 받아 승인일 때만 보내고, 구독은 결제 요청에 연결된 과외 저장본의 학생 이름을 넣으며 저장본이 없으면(결제일 연장 등) 보내지 않는다. 반려(PAYMENT_REJECTED)는 문구가 없어 보내지 않는다. 무효 토큰 해제(`PushTokenService.revokeInvalid`)는 AFTER_COMMIT에서도 저장되도록 REQUIRES_NEW다.
- 구현 메모 (#163): 스케줄 알림은 `PushReminderScheduler`(`SchedulingConfig`의 `@EnableScheduling`, cron · Asia/Seoul). 기록 알림은 5분마다 직전 5분 (from, to]에 끝난 미기록(SCHEDULED) 회차에 보내고 N은 기록 화면과 같은 `CycleTimeline.cycleOf`의 사이클 안 번호다. 미입금 알림은 매일 09:00 (상세는 [settlement.md](./settlement.md)의 미입금 알림 구현 메모). 리포트 미발송 재알림은 매일 09:00 생성 날짜가 이틀 전인 GENERATED 리포트(삭제 과외 제외, 종료 포함)에 보내고 문구는 가안이다. 기록 · 리포트 재알림은 발송 기록 없이 시간 · 날짜 창으로 1회를 맞춰서, 실행 시각에 서버가 꺼져 있으면 놓치고 서버가 여러 대면 중복된다.
- 한 사람이 여러 기기에서 허용할 수 있어 1:N이에요.

