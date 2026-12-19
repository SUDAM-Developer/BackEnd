# API — 인증

> 공통 규칙 · 응답 형식 · 성공/에러 코드: [README](./README.md)

## 인증

| Method | Path | 설명 |
| --- | --- | --- |
| `GET` | `/oauth2/authorization/kakao` | 카카오 로그인 시작 (Spring Security 제공) |
| `GET` | `/login/oauth2/code/kakao` | 카카오 콜백 |
| `POST` | `/api/v1/auth/reissue` | 토큰 재발급 (공개) |
| `POST` | `/api/v1/auth/logout` | 로그아웃 |

**카카오 콜백** — 필수 동의: `profile_nickname`, `account_email` (누락 시 `AUTH401_1`). 리다이렉트 대상은 `app.oauth2.success-redirect-uri` / `failure-redirect-uri`.
- 성공: `302 {성공 URI}#accessToken={AT}` + `Set-Cookie: refreshToken={RT}; Path=/; Max-Age=1209600; HttpOnly; SameSite=Lax` (개발 서버는 `Secure` 추가)
- 실패: `302 {실패 URI}#code={에러 코드}`

**인증 필터** — 서명 · 만료 · `typ=access` 확인 후 `jti`가 Redis 차단 목록(`bl:{jti}`)에 있는지 본다. AT 30분 / RT 14일.

| 상황 | HTTP | code |
| --- | --- | --- |
| 토큰 없음 | 401 | `COMMON401` |
| 만료 · 위조, RT를 AT 자리에 보냄 | 401 | `AUTH401_3` (재발급 후 재시도) |
| 로그아웃 · 탈퇴로 차단된 토큰 | 401 | `AUTH401_4` (바로 로그인 화면) |
| 권한 부족 | 403 | `COMMON403` |

**토큰 재발급** (`200`, `AUTH200_1`) — `Cookie: refreshToken={RT}`로 AT · RT를 함께 재발급(RTR). 응답 `{ accessToken }`, 새 RT는 위와 같은 쿠키로 내려간다.

| 상황 | HTTP | code |
| --- | --- | --- |
| 쿠키 누락, 서명 · 만료 실패, `typ≠refresh` | 401 | `AUTH401_3` |
| Redis에 `rt:{userId}` 없음 (로그아웃 · 탈퇴 · 만료) | 401 | `AUTH401_5` |
| 쿠키 RT ≠ 저장된 RT. 이때 `rt:{userId}`를 지워 모든 세션을 끊는다 | 401 | `AUTH401_6` |

**로그아웃** (`200`, `AUTH200_2`, `result: null`) — RT 삭제 + 요청 AT를 남은 만료 시간만큼 차단 + `refreshToken` 쿠키 삭제. 같은 AT로 다시 호출하면 `AUTH401_4`.

## QA 테스트 로그인

> `SUDAM_QA_LOGIN_ENABLED=true`인 서버에서만 열린다 (꺼져 있으면 404). 운영 서버에서는 켜지 않는다. Swagger에는 나오지 않는다.

| Method | Path | 설명 |
| --- | --- | --- |
| `GET` | `/api/v1/qa-auth/login?account={계정}&key={키}` | 카카오 없이 QA 계정으로 로그인 (공개) |

브라우저 주소창으로 연다. 카카오 콜백 성공과 똑같이 `302 {성공 URI}#accessToken={AT}` + `Set-Cookie: refreshToken={RT}`로 응답하므로 프론트는 로그인 성공 처리를 그대로 쓴다.
- `account`: `qa-` + 소문자 · 숫자 · 하이픈 1~40자 (예: `qa-1`, `qa-front-kim`). 없는 계정이면 카카오 첫 로그인처럼 선생님으로 가입된다.
- `key`: 서버의 `SUDAM_QA_LOGIN_KEY`. 팀 내부에서만 공유한다.
- 실패는 리다이렉트하지 않고 JSON 에러로 응답한다.

**시작 상태** — 계정 이름이 아래 이름과 같거나 뒤에 `-`를 붙인 이름(`qa-seed-2`, `qa-teaching-front`)이면 로그인할 때 그 상태까지 채운다. 그 밖의 이름은 아무것도 채우지 않는다.

| 계정 이름 | 로그인 직후 상태 (`GET /users/me`의 `status`) | 첫 화면 |
| --- | --- | --- |
| 그 밖 (`qa-1` 등) | `TERMS_REQUIRED` | 약관 동의 |
| `qa-terms` | `PROFILE_REQUIRED` | 프로필 입력 |
| `qa-profile` | `STAGE_REQUIRED` (프로필 `QA선생님` · 영어) | 가입 단계 선택 |
| `qa-preparing` | `ACTIVE`, 첫 과외 준비 · 과외 없음 | 준비 중 홈 (탭 잠금) |
| `qa-teaching` | `ACTIVE`, 이미 과외 중 · 과외 없음 | 빈 홈 |
| `qa-seed` | `ACTIVE`, 시연용 가상 데이터 (선생님 `한서윤` · 과외 5개) | 데이터가 있는 홈 |

- 로그인할 때마다 **모자란 단계만** 채운다. 이미 지난 단계는 건드리지 않아 QA 중 바꾼 값(프로필 · 가입 단계 등)이 유지된다. `qa-seed`는 과외가 하나도 없을 때만 가상 데이터를 다시 만든다.
- **처음 상태로 되돌리기**: 그 계정으로 탈퇴(`DELETE /api/v1/users/me`)하고 같은 이름으로 다시 로그인한다. 탈퇴하면 `provider_id`가 비워져 새 회원으로 가입되고 시작 상태가 새로 채워진다.
- RT가 회원당 1개라 **같은 계정에 두 사람이 로그인하면 먼저 들어온 쪽 세션이 끊긴다.** 사람마다 `qa-seed-front`, `qa-seed-back`처럼 뒤에 이름을 붙여 쓴다.

| 상황 | HTTP | code |
| --- | --- | --- |
| 키 누락 · 불일치 | 401 | `AUTH401_7` |
| `qa-` 형식이 아닌 계정 (실제 카카오 회원번호 포함) | 400 | `AUTH400_2` |

---
