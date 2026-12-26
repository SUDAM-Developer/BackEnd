# API — 사용자

> 공통 규칙 · 응답 형식 · 성공/에러 코드: [README](./README.md)

## 사용자

모두 본인(`/me`) 자원. 온보딩 순서: 약관 동의 → 프로필 등록 → 가입 단계 선택 (`GET /users/me`의 `status`로 안내).

| Method | Path | 성공 | 설명 |
| --- | --- | --- | --- |
| `GET` | `/api/v1/users/me` | `USER200_2` | 내 정보 |
| `POST` | `/api/v1/users/me/terms-agreements` | `USER201_1` | 약관 동의 |
| `POST` | `/api/v1/users/me/profile` | `USER201_2` | 프로필 등록 |
| `PUT` | `/api/v1/users/me/profile` | `USER200_4` | 프로필 수정 (전체 교체) |
| `PUT` | `/api/v1/users/me/onboarding-stage` | `USER200_5` | 가입 단계 선택 (응답은 [온보딩](./onboarding.md)과 같음) |
| `GET` | `/api/v1/users/me/settings` | `USER200_3` | 설정 조회 |
| `GET` | `/api/v1/users/me/withdrawal-check` | `USER200_6` | 탈퇴 전 확인 (탈퇴 시트 경고 박스) |
| `DELETE` | `/api/v1/users/me` | `USER200_1` | 회원 탈퇴 |

**내 정보** — `{ role: "TEACHER", name: string|null, status }`. `status`는 계산값: 현재 필수 약관 중 미동의가 있으면 `TERMS_REQUIRED`, 프로필이 없으면 `PROFILE_REQUIRED`, 가입 단계(1.1.5)를 아직 고르지 않았으면 `STAGE_REQUIRED`, 그 외 `ACTIVE`. 에러 `USER404_1`.

**약관 동의** — 요청 `{ termsCodes: ["SERVICE", "PRIVACY", "CONTACT"] }` (1개 이상, 중복 무시). 각 코드의 현재 최신 버전에 동의 기록. 응답 `{ agreements: [{ code, agreedAt }] }`. 멱등(이미 동의했으면 기존 `agreedAt`). 약관 행은 환경마다 직접 INSERT (`docs/architecture.md`).
- `COMMON400` 빈 목록 · 알 수 없는 코드 / `USER400_1` 필수 약관 누락(부분 저장 없음) / `USER404_1`

**프로필 등록 · 수정** — 요청 `{ name: 2~10자 · 한글과 영문만(공백 · 숫자 · 특수문자 불가), subjects: [ENGLISH|MATH|KOREAN|SCIENCE|SOCIAL|OTHER] (1개 이상), subjectOther: 20자 이내, OTHER일 때 필수 }`. 응답 등록 `{ createdAt }`, 수정 `{ updatedAt }`. 약관 동의 여부는 검사하지 않는다.
- `COMMON400` 검증 실패 / `USER400_2` OTHER인데 `subjectOther` 없음 / 등록: `USER404_1`, `USER409_1` 이미 있음 / 수정: `USER404_2` 프로필 없음

**설정 조회** — 모든 값은 DB 값이다. 결제 · 이용권 상태 계산은 [payment.md](./payment.md#상태-계산-저장하지-않음). 에러 `USER404_2`.

```json
{
  "profile": { "name": "한서윤", "subjects": [ { "code": "ENGLISH", "name": "영어" }, { "code": "OTHER", "name": "논술" } ] },
  "account": { "provider": "KAKAO" },
  "intro": { "status": "UNLOCKED", "unlockedAt": "2026-12-14T15:02:00" },
  "curriculumPass": {
    "availableCount": 1, "nearestExpiresAt": "2027-01-14T15:02:00", "hasPendingRequest": false,
    "items": [ { "passId": 1, "status": "AVAILABLE", "expiresAt": "2027-01-14T15:02:00", "extended": false, "extendable": true, "usedStudentName": null } ]
  },
  "subscription": { "status": "ACTIVE", "nextBillingOn": "2027-01-14", "hasPendingRequest": false },
  "notification": { "sentCount": 12, "pushEnabled": true }
}
```

`notification.sentCount`는 '발송 기록 N건'으로, 내 공유 기록 중 `SENT` · `VIEWED` 건수다. [발송 기록](./share.md#발송-기록-조회--get-apiv1sharestab-200-share200_3)의 보냄 + 확인함 탭 합과 같고, 발송 전(`REQUESTED`) · 보내지 않기(`DISMISSED`)는 세지 않는다. `notification.pushEnabled`는 홈 화면 알림 상태로, 해제되지 않은 [푸시 토큰](./push.md)이 하나라도 있으면 `true`다. 기기를 구분하지 않는 계정 기준이다.

`subjects[].name`은 `OTHER`면 `subjectOther` 값. `intro.status`는 `UNLOCKED` 전문 열림 · `PENDING` 묶음 승인 대기 · `DIAGNOSED` 무료 진단만 봄 · `NONE` 없음이고, 계산 규칙은 [소개서 API](./intro.md#조회-응답)와 같다. `curriculumPass.items[]`는 이용권 전체(만료가 가까운 순)이고 `nearestExpiresAt`은 사용 가능한 것 중 가장 이른 기한이다. `hasPendingRequest`는 이용권 쪽이 묶음 · 이용권 결제, 구독 쪽이 구독 결제의 승인 대기 여부다.

**탈퇴 전 확인** — 탈퇴 시트(1.2.3, HI-FI T-39)의 경고 박스용 읽기 API. 아무것도 바꾸지 않는다.

```json
{
  "pendingConfirmCount": 2,
  "pendingConfirms": [
    { "invoiceId": 12, "tutoringId": 22, "studentName": "김도윤", "balance": 80000 },
    { "invoiceId": 11, "tutoringId": 21, "studentName": "윤서아", "balance": 160000 }
  ],
  "hasPendingPayment": false,
  "hasActiveSubscription": true,
  "hasAvailablePass": true
}
```

- `pendingConfirms` — 입금 확인 대기 청구: 학부모가 [입금했어요]를 눌러 `CONFIRM_REQUESTED`인 청구(삭제되지 않은 과외, 종료 포함). 요청 시각 순. `balance`는 청구액 − 받은 돈. 탈퇴하면 학부모 링크와 함께 [입금했어요]도 사라진다는 안내('입금 확인 대기 중인 교육비가 N건 있어요 (학생 이름 잔액, …)')에 쓴다.
- `hasPendingPayment` — 수담 결제(소개서 묶음 · 커리큘럼 이용권 · 구독) 중 승인 대기(`PENDING`)가 있는지.
- `hasActiveSubscription` — 구독 상태가 `ACTIVE` 또는 `GRACE`(유예 중).
- `hasAvailablePass` — 쓰지 않은 커리큘럼 이용권(`AVAILABLE`)이 1장 이상.
- 세 결제 값 중 하나라도 `true`면 '결제 · 이용권은 환불되지 않아요'를 보인다. 프로필이 없으면(온보딩 중) 셋 다 `false`. 계산 규칙은 설정 조회와 같다([payment.md](./payment.md#상태-계산-저장하지-않음)).

**회원 탈퇴** — 한 트랜잭션에서 아래를 모두 처리하고, 토큰 처리는 로그아웃과 같다. 같은 카카오 계정으로 다시 로그인하면 새 회원. 에러 `USER404_1`. 완료 토스트('탈퇴했어요 · 계정과 기록, 학부모 · 학생 연락처를 삭제했어요')와 같은 범위다.

- 계정: 논리 삭제(`withdrawn_at`), `email` · `provider_id`를 `NULL`로 파기.
- 첫 과외 준비: 과외 임시 저장 · 소개서(칸 · 입력 임시 저장 포함) · 커리큘럼(단계 · 교재 포함) · 상담 학생 행 삭제.
- 과외: 모든 과외(진행 중 · 종료)를 논리 삭제(`deleted_at`)하고 학생 이름을 `NULL`로 파기 (#174).
- 학부모 · 학생: 모든 참여자를 논리 삭제(`removed_at`)하고 연락처(`phone`) · 링크 토큰을 `NULL`로 파기. 수업 종료처럼 30일 보기 기간을 두지 않고 **바로 닫힌다** — 이후 `/api/v1/links/{token}/…`는 `PARTICIPANT404_1`, 학부모 캘린더 피드는 `SCHEDULE404_4`.
- 수업 기록: 회차 기록(`session_records`: 관찰 메모 · 다음 숙제 · 이해도) · 진도(`session_progress`) 행 삭제. 리포트 코멘트 · AI 초안 원본 · 부드럽게 바꾼 문장은 `NULL`, 선생님 일정은 논리 삭제 + 메모 `NULL`.
- 캘린더 구독: 선생님 · 학부모 구독 주소 모두 폐기.
- 푸시 토큰: 모든 기기의 `push_tokens` 행 삭제. 이후 그 기기로 알림이 가지 않는다 (로그아웃은 토큰을 건드리지 않으므로 프론트가 로그아웃 전에 `DELETE /api/v1/push-tokens`를 부른다).
- 남기는 것: 회차 · 사이클 · 청구 · 입금 · 리포트 숫자 · 공유 기록 · 결제 요청 · 이용권 행. 개인을 알아볼 글이 없고, 과외 행을 FK로 가리켜 논리 삭제한 과외 밑에 그대로 둔다(어느 화면에서도 조회되지 않는다). 청구 · 과외 정책의 선생님 계좌(암호화)도 남는다.
- 카카오 연결 끊기: 커밋 뒤 `POST https://kapi.kakao.com/v1/user/unlink`(`Authorization: KakaoAK {sudam.kakao.admin-key}`, form `target_id_type=user_id&target_id={탈퇴 전 provider_id}`). 탈퇴 트랜잭션이 회원번호를 비우기 전에 `UserWithdrawnEvent`에 담고 `UserWithdrawnListener`(`@TransactionalEventListener(AFTER_COMMIT)`)가 부른다. 연결 3초 · 응답 5초. 키가 비었거나 카카오가 실패해도 탈퇴 응답은 성공(`USER200_1`)이고 warn 로그만 남긴다.
- 이 수정 전에 탈퇴한 선생님의 데이터는 마이그레이션 V15가 같은 범위로 정리한다(카카오 연결 끊기는 회원번호가 이미 지워져 할 수 없다).

---
