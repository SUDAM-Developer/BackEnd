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

---
