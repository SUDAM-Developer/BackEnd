# API — 소개서

> 공통 규칙 · 응답 형식 · 성공/에러 코드: [README](./README.md) · 테이블: [ERD 첫 과외 준비](../erd/prep.md)

첫 과외 소개서 (11.2). 흐름은 입력(T-24) → 무료 진단 · 미리보기(T-30, 결제 전) → 전문(T-25, 묶음 결제 승인 후)이다. 선생님당 1개이고, 다시 만들면 덮어쓴다.

**아직 없는 것:** 진단 · 초안 생성(11.2.2). [무료 진단 받기] · [다시 만들기]가 부를 생성 API는 AI 작업에서 더한다. 지금은 입력 저장 뒤 칸이 비어 있다(`sections: []`).

| 메서드 | 경로 | 코드 | 설명 |
| --- | --- | --- | --- |
| `PUT` | `/api/v1/intros/me` | `INTRO200_1` | 입력 저장 (덮어쓰기) |
| `GET` | `/api/v1/intros/me` | `INTRO200_2` | 소개서 조회 (화면 분기) |
| `PATCH` | `/api/v1/intros/me/sections/{sectionKey}` | `INTRO200_3` | 칸 [직접 수정] → [완료] |
| `PATCH` | `/api/v1/intros/me/length` | `INTRO200_4` | 길이 칩 |
| `POST` | `/api/v1/intros/me/copies` | `INTRO200_5` | [복사하기] 시각 기록 |

다섯 API 모두 성공하면 아래 **조회 응답**과 같은 모양을 돌려준다. 프로필이 없으면 `INTRO404_3`.

## 입력 저장

```json
{
  "schoolMajor": "이화여대 영어교육과",
  "currentStatus": { "code": "ENROLLED" },
  "targetLevel": { "code": "HIGH" },
  "fitStudent": { "code": "TOP_KEEP" },
  "experience": { "code": "OTHER", "other": "교회 학생부 교사" },
  "strengths": [ { "code": "EXAM_ANALYSIS" }, { "code": "OTHER", "other": "영어 회화" } ],
  "style": { "code": "SCHOOL_EXAM" },
  "achievementLine": "3등급이던 모의고사를 6개월 만에 1등급으로 올렸어요"
}
```

| 필드 | 필수 | 코드 · 제약 |
| --- | --- | --- |
| `schoolMajor` | O | 1~24자, 공백만이면 400. 앞뒤 공백은 지워 저장 |
| `currentStatus` 현재 상황 | O | `ENROLLED` 재학생 · `ON_LEAVE` 휴학생 · `GRADUATED` 졸업 · `OTHER` |
| `targetLevel` 가르칠 학생 | O | `ELEMENTARY` 초등 · `MIDDLE` 중등 · `HIGH` 고등 · `OTHER` |
| `fitStudent` 잘 맞는 학생 | O | `BASICS` 기초부터 차근차근 · `LOWER_TO_MIDDLE` 중하위권 성적 상승 · `TOP_KEEP` 상위권 굳히기 · `SCHOOL_EXAM` 내신 집중 · `SUNEUNG` 수능 집중 · `OTHER` |
| `experience` 가르쳐 본 경험 | O | `NONE` 과외 경험 없음 · `MENTORING` 멘토링 · 튜터 · `ACADEMY_ASSISTANT` 학원 조교 · `ACADEMY_TEACHER` 학원 강사 · `OTHER` |
| `strengths` 내 강점 | O | 1~2개, 같은 코드 두 번 불가. `GRADES` 성적 · 등급 · `EASY_EXPLAIN` 개념을 쉽게 설명 · `EXAM_ANALYSIS` 학교 기출 분석 · `HOMEWORK_CARE` 숙제 · 오답 관리 · `DIAGNOSIS` 진단 후 맞춤 진도 · `OWN_STRUGGLE` 경험담 공유 · `OTHER` (기타도 1개로 셈) |
| `style` 수업 스타일 | O | `CONCEPT` 개념 위주 · `PROBLEM` 문제풀이 위주 · `SCHOOL_EXAM` 내신 대비 · `SUNEUNG` 수능 대비 · `OTHER` |
| `achievementLine` | X | 80자. 공백만이면 쓰지 않은 것으로 봄 |

- 칩 그룹은 `{ code, other }`다. `code`가 `OTHER`면 `other`(1~20자)가 있어야 하고, 아니면 `other`는 무시한다.
- HI-FI(T-24)에는 아직 [기타] 칩이 없다. 쓰지 않으면 `OTHER`를 보내지 않으면 된다.
- 검증 실패는 `COMMON400`이고, `result`에 필드가 담긴다: `targetLevel`, `experience.otherFilled`(기타 빈칸), `strengths`(개수), `strengthsDistinct`(중복) 등.
- 생성 중(`aiStatus = PENDING`)이면 `INTRO409_1`.
- 이미 만든 칸은 그대로 둔다. 새 입력은 다음 생성 때 반영된다.

## 조회 응답

```json
{
  "status": "DIAGNOSED",
  "referenceCount": null,
  "typicalLength": { "min": 900, "max": 2300 },
  "subjects": ["ENGLISH"], "subjectOther": null,
  "inputs": { "schoolMajor": "이화여대 영어교육과", "currentStatus": { "code": "ENROLLED", "other": null }, "...": "입력 저장 본문과 같은 모양" },
  "aiStatus": "DONE", "lengthMode": "NORMAL", "copiedAt": null,
  "totalLength": 1600,
  "sections": [
    { "sectionKey": "HEADLINE", "sortOrder": 1, "title": "한 줄 소개", "core": true, "usagePercent": 49,
      "fillStatus": "FILLED", "isAiDraft": true, "isLocked": true, "body": null, "length": 38 },
    { "sectionKey": "CARE", "sortOrder": 6, "title": "관리 방식", "core": true, "usagePercent": 70,
      "fillStatus": "SUDAM_FILLS", "isAiDraft": true, "isLocked": false, "body": "숙제는 다음 수업 첫 10분에 …", "length": 120 }
  ]
}
```

- `status`로 화면을 고른다.
  - `NONE`: 진단 전 → 입력(T-24)
  - `DIAGNOSED`: 진단만 봄 → 진단 미리보기(T-30)
  - `PENDING`: 묶음 결제 승인 대기 → 미리보기 유지
  - `UNLOCKED`: 전문(T-25)
- 우선순위는 `UNLOCKED > PENDING > DIAGNOSED > NONE`이다. 설정 응답 `intro.status`도 같은 값을 쓴다.
- **결제 승인 전에는 공개 칸 하나만 `body`가 있다.** 공개 칸은 관리 방식(`CARE`)이고, 관리 방식 칸이 없으면 첫 칸이다. 나머지 칸은 `isLocked: true`, `body: null`이다. 블러 칸의 실제 본문은 클라이언트로 보내지 않는다 (11.2.3). `length`는 잠긴 칸도 내려준다.
- `sections`는 `sortOrder` 순이다. 8칸은 `HEADLINE` 한 줄 소개 · `ABOUT` 선생님 소개 · `STYLE` 수업 방식 · `FIT` 잘 맞는 학생 · `CURRICULUM` 커리큘럼 · 교재 · `CARE` 관리 방식 · `PROOF` 성과 · 내 경험 · `GUIDE` 수업 안내 · 상담이다.
- `core`는 짧게(SHORT)에서도 보이는 5칸이다. 해당 칸은 한 줄 소개 · 선생님 소개 · 수업 방식 · 관리 방식 · 수업 안내다.
- `fillStatus`(진단 배지): `FILLED` 작성됨 · `SUDAM_FILLS` 수담이 채워요 · `BETTER_IF_WRITTEN` 쓰면 더 좋아요.
- `totalLength`는 모든 칸의 글자 수 합이고, 진단의 '약 n자'에 쓴다. 전문 화면의 '지금 n자'는 `lengthMode`에 맞는 칸의 `length`를 더한다.
- `referenceCount`(인기 선생님 소개서 N건), `typicalLength`, `usagePercent`는 설정값(`sudam.intro.*`)이다. 건수가 확정되기 전에는 `referenceCount`가 `null`이므로 화면은 'N'으로 둔다.
- `subjects`는 프로필 과목이고, 머리 카드 'OO대 · 영어 · 고등학생'에 쓴다.
- 관리 방식 칸의 '선택한 강점인 ○○을 반영했어요'는 `inputs.strengths`로 만든다.
- 소개서가 없으면 `inputs` · `aiStatus` · `lengthMode` · `copiedAt`은 `null`이고, `sections`는 `[]`다.

## 고치기 · 길이 · 복사 (결제 승인 후)

- **칸 고치기:** 요청 `{ "body": "…" }`. 1~1000자이고, 앞뒤 공백은 지워 저장한다. 고치면 그 칸의 `isAiDraft`가 `false`가 된다. `sectionKey`가 잘못되면 `COMMON400`(`result.sectionKey`)이다.
- **길이:** 요청 `{ "lengthMode": "SHORT" }`. 값은 `SHORT` 또는 `NORMAL`이다.
- **복사:** 본문 없이 보낸다. `copiedAt`만 남는다. 복사할 글은 프론트가 보이는 칸을 '[칸 이름]\n본문'으로 묶어 만든다.

| 상황 | 코드 |
| --- | --- |
| 결제 승인 전 (`intro_unlocked_at` 없음) | `INTRO403_1` |
| 소개서가 없음 | `INTRO404_1` |
| 그 칸이 만들어지지 않음 (고치기) | `INTRO404_2` |
| 생성 중 (고치기) | `INTRO409_1` |
