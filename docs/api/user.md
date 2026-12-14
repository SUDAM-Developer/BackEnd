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
| `DELETE` | `/api/v1/users/me` | `USER200_1` | 회원 탈퇴 |

**내 정보** — `{ role: "TEACHER", name: string|null, status }`. `status`는 계산값: 현재 필수 약관 중 미동의가 있으면 `TERMS_REQUIRED`, 프로필이 없으면 `PROFILE_REQUIRED`, 가입 단계(1.1.5)를 아직 고르지 않았으면 `STAGE_REQUIRED`, 그 외 `ACTIVE`. 에러 `USER404_1`.

**약관 동의** — 요청 `{ termsCodes: ["SERVICE", "PRIVACY", "CONTACT"] }` (1개 이상, 중복 무시). 각 코드의 현재 최신 버전에 동의 기록. 응답 `{ agreements: [{ code, agreedAt }] }`. 멱등(이미 동의했으면 기존 `agreedAt`). 약관 행은 환경마다 직접 INSERT (`docs/architecture.md`).
- `COMMON400` 빈 목록 · 알 수 없는 코드 / `USER400_1` 필수 약관 누락(부분 저장 없음) / `USER404_1`

**프로필 등록 · 수정** — 요청 `{ name: 2~10자, subjects: [ENGLISH|MATH|KOREAN|SCIENCE|SOCIAL|OTHER] (1개 이상), subjectOther: 20자 이내, OTHER일 때 필수 }`. 응답 등록 `{ createdAt }`, 수정 `{ updatedAt }`. 약관 동의 여부는 검사하지 않는다.
- `COMMON400` 검증 실패 / `USER400_2` OTHER인데 `subjectOther` 없음 / 등록: `USER404_1`, `USER409_1` 이미 있음 / 수정: `USER404_2` 프로필 없음

**설정 조회** — `notification`만 알림 도메인 전까지 고정 기본값이고 나머지는 DB 값이다. 결제 · 이용권 상태 계산은 [payment.md](./payment.md#상태-계산-저장하지-않음). 에러 `USER404_2`.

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
  "notification": { "sentCount": 0, "pushEnabled": false }
}
```

`subjects[].name`은 `OTHER`면 `subjectOther` 값. `intro.status`는 `UNLOCKED` 전문 열림 · `PENDING` 묶음 승인 대기 · `DIAGNOSED` 무료 진단만 봄 · `NONE` 없음이고, 계산 규칙은 [소개서 API](./intro.md#조회-응답)와 같다. `curriculumPass.items[]`는 이용권 전체(만료가 가까운 순)이고 `nearestExpiresAt`은 사용 가능한 것 중 가장 이른 기한이다. `hasPendingRequest`는 이용권 쪽이 묶음 · 이용권 결제, 구독 쪽이 구독 결제의 승인 대기 여부다.

**회원 탈퇴** — 논리 삭제(`withdrawn_at`), `email` · `provider_id`를 `NULL`로 파기, 토큰 처리는 로그아웃과 같다. 같은 카카오 계정으로 다시 로그인하면 새 회원. 에러 `USER404_1`.

---
