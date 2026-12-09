# API — 사용자

> 공통 규칙 · 응답 형식 · 성공/에러 코드: [README](./README.md)

## 사용자

모두 본인(`/me`) 자원. 온보딩 순서: 약관 동의 → 프로필 등록 (`GET /users/me`의 `status`로 안내).

| Method | Path | 성공 | 설명 |
| --- | --- | --- | --- |
| `GET` | `/api/v1/users/me` | `USER200_2` | 내 정보 |
| `POST` | `/api/v1/users/me/terms-agreements` | `USER201_1` | 약관 동의 |
| `POST` | `/api/v1/users/me/profile` | `USER201_2` | 프로필 등록 |
| `PUT` | `/api/v1/users/me/profile` | `USER200_4` | 프로필 수정 (전체 교체) |
| `GET` | `/api/v1/users/me/settings` | `USER200_3` | 설정 조회 |
| `DELETE` | `/api/v1/users/me` | `USER200_1` | 회원 탈퇴 |

**내 정보** — `{ role: "TEACHER", name: string|null, status }`. `status`는 계산값: 현재 필수 약관 중 미동의가 있으면 `TERMS_REQUIRED`, 프로필이 없으면 `PROFILE_REQUIRED`, 그 외 `ACTIVE`. 에러 `USER404_1`.

**약관 동의** — 요청 `{ termsCodes: ["SERVICE", "PRIVACY", "CONTACT"] }` (1개 이상, 중복 무시). 각 코드의 현재 최신 버전에 동의 기록. 응답 `{ agreements: [{ code, agreedAt }] }`. 멱등(이미 동의했으면 기존 `agreedAt`). 약관 행은 환경마다 직접 INSERT (`docs/architecture.md`).
- `COMMON400` 빈 목록 · 알 수 없는 코드 / `USER400_1` 필수 약관 누락(부분 저장 없음) / `USER404_1`

**프로필 등록 · 수정** — 요청 `{ name: 2~10자, subjects: [ENGLISH|MATH|KOREAN|SCIENCE|SOCIAL|OTHER] (1개 이상), subjectOther: 20자 이내, OTHER일 때 필수 }`. 응답 등록 `{ createdAt }`, 수정 `{ updatedAt }`. 약관 동의 여부는 검사하지 않는다.
- `COMMON400` 검증 실패 / `USER400_2` OTHER인데 `subjectOther` 없음 / 등록: `USER404_1`, `USER409_1` 이미 있음 / 수정: `USER404_2` 프로필 없음

**설정 조회** — `profile` · `account`만 DB 값, 나머지는 해당 도메인 전까지 고정 기본값. 에러 `USER404_2`.

```json
{
  "profile": { "name": "한서윤", "subjects": [ { "code": "ENGLISH", "name": "영어" }, { "code": "OTHER", "name": "논술" } ] },
  "account": { "provider": "KAKAO" },
  "intro": { "status": "NONE", "unlockedAt": null },
  "curriculumPass": { "availableCount": 0, "nearestExpiresAt": null, "hasPendingRequest": false },
  "subscription": { "status": "NONE", "nextBillingOn": null, "hasPendingRequest": false },
  "notification": { "sentCount": 0, "pushEnabled": false }
}
```

`subjects[].name`은 `OTHER`면 `subjectOther` 값.

**회원 탈퇴** — 논리 삭제(`withdrawn_at`), `email` · `provider_id`를 `NULL`로 파기, 토큰 처리는 로그아웃과 같다. 같은 카카오 계정으로 다시 로그인하면 새 회원. 에러 `USER404_1`.

---
