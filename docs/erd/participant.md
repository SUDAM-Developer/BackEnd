# ERD — 참여자

> 공통 규칙 · 테이블 목록 · 관계도: [README](./README.md)

## 4. 참여자 도메인

참여자(과외 소속)와 사용자(계정)를 분리하고 앱 가입 때 user_id만 연결해요. 카드마다 같은 링크 주소(/l/{token}/…)를 넣어야 해서 링크 토큰은 원문으로 저장해요.

### participants (과외 참여자)

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `id` | BIGINT UNSIGNED | PK |  |
| `user_id` | BIGINT UNSIGNED | NULL, FK → users | 앱 가입 시 연결 (P1) |
| `tutoring_id` | BIGINT UNSIGNED | FK → tutorings |  |
| `role` | ENUM(‘PARENT’,‘STUDENT’) | NOT NULL | 학부모 최대 2, 학생 1 (앱 검증) |
| `label` | ENUM(‘MOTHER’,‘FATHER’,‘GUARDIAN’) | NULL | 어머님 / 아버님 / 보호자님 (2.4.1 호칭, 선택하지 않으면 GUARDIAN). 학부모만 |
| `phone` | VARCHAR(11) | NULL | 학부모 필수 · 학생 선택 (2.4.1). 삭제 시 NULL |
| `link_token` | VARCHAR(64) | NULL, UNIQUE | 링크 토큰 원문. 재발급은 덮어쓰기, 폐기는 NULL |
| `link_issued_at` | DATETIME | NULL | 발급 · 재발급 시각 |
| `link_expires_at` | DATETIME | NULL | 진행 중에는 NULL. 수업 종료 시 종료 시각 + 30일 (`Participant.expireLinkAt`, #132) |
| `receive_method` | ENUM(‘LINK’,‘APP’,‘NONE’) | NOT NULL, DEFAULT ‘LINK’ | LINK = 링크 / APP = 앱 (P1) / NONE = 받지 않음 |
| `notification_consent` | ENUM(‘PENDING’,‘AGREED’,‘REJECTED’) | NOT NULL, DEFAULT ‘PENDING’ | 초대 수락 (9.1.2). PENDING = ‘초대 수락 대기’(링크 열기 전), AGREED = 링크를 처음 열어 초대 수락. 학부모가 고르는 동의 · 거부 화면은 없어요 (Hi-fi L-07) |
| `notification_consent_at` | DATETIME | NULL | 수락 시각. AGREED로 바뀔 때 발송 기록 ‘초대 수락’(열람) + 선생님 ‘초대 수락’ 푸시(UT 이후) |
| `guardian_consent_at` | DATETIME | NULL | 자녀 알림 동의 (STUDENT 행) |
| `guardian_consent_by` | BIGINT UNSIGNED | NULL, FK → participants | 동의한 학부모 (STUDENT 행) |
| `created_at / updated_at` | DATETIME | NOT NULL |  |
| `removed_at` | DATETIME | NULL | 논리 삭제. link_token도 NULL |
- 제약: INDEX(tutoring_id, role), UNIQUE(tutoring_id, user_id). 앱 검증: PARENT면 phone 필수, guardian_consent_*는 STUDENT만. 과외 만들기 때 학부모 1명은 필수(2.4.1). 두 번째 학부모는 링크 관리(7.1.4)에서 추가.
- 링크 열기 순서 (9.1.1): 토큰으로 참여자 조회 → 만료 · 삭제 · 과외 삭제 확인 → 처음 열면 초대 수락(PENDING → AGREED) → 역할별 화면. 종료된 과외는 link_expires_at까지 보기만 가능.
- 구현 메모 (#77): 별도 API 없이 학부모 링크 조회 API가 `resolveParent` 다음에 `ParticipantLinkService.acceptInvite`를 호출해요 (L-07 수업 계획서 · 과외 안내 `GET /api/v1/links/{token}`, 리포트 열기, 보강 링크 열기). `WHERE notification_consent = 'PENDING'` 조건부 UPDATE가 1행을 바꿨을 때만 link_shares에 INVITE_ACCEPTED를 남겨서 동시에 열려도 1건이에요. REJECTED를 만드는 경로는 아직 없어요.
- 본인 인증(문자 인증)은 하지 않아요. 링크 토큰이 곧 열쇠예요. 보완: 추측할 수 없는 토큰, 재발급 · 폐기, 수업 종료 30일 후 만료, 링크 페이지 noindex · Referrer-Policy: no-referrer, 처음 열림 알림(초대 수락), 없는 토큰 반복 요청 제한(레디스).
- 링크 재발급 · 참여자 삭제 때 그 참여자의 캘린더 구독(calendar_subscriptions)도 함께 폐기해요 (9.2.3). 같은 트랜잭션에서 `CalendarSubscriptionService.revokeForParticipant(participantId)`를 불러요 (#137에서 만듦). 링크 재발급 · 삭제 API는 P1이라 아직 호출하는 곳이 없어요 (#124 닫음). 그전까지 삭제 · 만료된 참여자의 구독은 캘린더 피드가 `isOpenParentLink`로 막아요.
- 회원 탈퇴(#174): 선생님의 모든 참여자를 `Participant.remove`로 논리 삭제해요(phone · link_token NULL). 수업 종료와 달리 30일 보기 기간 없이 바로 닫히고, 캘린더 구독도 `revokeForParticipant`로 폐기해요. 그 전에 탈퇴해 데이터가 남은 선생님의 링크도 `isOpenParentLink`가 선생님 탈퇴(users.withdrawn_at)를 확인해 닫아요.
- 받는 사람 상태(7.2.2)는 계산해요. 선생님이 링크를 껐으면(link_token NULL) 먼저 '링크 끔'이에요. 학부모: 링크로 보는 중(AGREED) / 초대 수락 대기(PENDING) / 수신 거부(REJECTED). 학생: 링크로 보는 중 / 자녀 동의 대기(현재 학년 1~8 또는 기타(0)이고 guardian_consent_at NULL). 받지 않음 = NONE. 학생 행은 번호가 있을 때만 만들므로 '초대 안 함'(번호 없음)은 계산하지 않고, 학생 행이 없으면 프론트가 그려요.

