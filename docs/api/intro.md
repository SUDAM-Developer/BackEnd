# API — 소개서

> 공통 규칙 · 응답 형식 · 성공/에러 코드: [README](./README.md) · 테이블: [ERD 첫 과외 준비](../erd/prep.md)

첫 과외 소개서 (11.2). 흐름은 입력(T-24) → 무료 진단 · 미리보기(T-30, 결제 전) → 전문(T-25, 묶음 결제 승인 후)이다. 선생님당 1개이고, 다시 만들면 덮어쓴다.

프론트 순서는 [무료 진단 받기] = `PUT`(입력 저장) → `POST /generation`(8칸 생성)이다. 입력만 저장하면 칸은 비어 있다(`sections: []`). 필수 칸을 다 채우기 전에는 `PUT /draft`로 임시 저장하고, 다시 들어오면 조회 응답의 `draft`로 이어 쓴다.

| 메서드 | 경로 | 코드 | 설명 |
| --- | --- | --- | --- |
| `PUT` | `/api/v1/intros/me` | `INTRO200_1` | 입력 저장 (덮어쓰기) |
| `PUT` | `/api/v1/intros/me/draft` | `INTRO200_7` | 작성 중인 입력 임시 저장 (덮어쓰기) |
| `POST` | `/api/v1/intros/me/generation` | `INTRO200_6` | AI 진단 · 초안 생성 ([무료 진단 받기] · [다시 만들기] · [다시 시도]) |
| `GET` | `/api/v1/intros/me` | `INTRO200_2` | 소개서 조회 (화면 분기) |
| `PATCH` | `/api/v1/intros/me/sections/{sectionKey}` | `INTRO200_3` | 칸 [직접 수정] → [완료] |
| `PATCH` | `/api/v1/intros/me/length` | `INTRO200_4` | 길이 칩 |
| `POST` | `/api/v1/intros/me/copies` | `INTRO200_5` | [복사하기] 시각 기록 |

일곱 API 모두 성공하면 아래 **조회 응답**과 같은 모양을 돌려준다. 프로필이 없으면 `INTRO404_3`.

## 입력 저장

```json
{
  "schoolMajor": "이화여대 영어교육과",
  "currentStatus": { "code": "ENROLLED" },
  "targetLevels": [ { "code": "MIDDLE" }, { "code": "HIGH" } ],
  "fitStudents": [ { "code": "TOP_KEEP" }, { "code": "SCHOOL_EXAM" } ],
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
| `targetLevels` 가르칠 학생 | O | 1개 이상, 같은 코드 두 번 불가. `ELEMENTARY` 초등 · `MIDDLE` 중등 · `HIGH` 고등 · `OTHER` |
| `fitStudents` 잘 맞는 학생 | O | 1~3개, 같은 코드 두 번 불가. `BASICS` 기초부터 차근차근 · `LOWER_TO_MIDDLE` 중하위권 성적 상승 · `TOP_KEEP` 상위권 굳히기 · `SCHOOL_EXAM` 내신 집중 · `SUNEUNG` 수능 집중 · `OTHER` |
| `experience` 가르쳐 본 경험 | O | `NONE` 과외 경험 없음 · `MENTORING` 멘토링 · 튜터 · `ACADEMY_ASSISTANT` 학원 조교 · `ACADEMY_TEACHER` 학원 강사 · `OTHER` |
| `strengths` 내 강점 | O | 1~2개, 같은 코드 두 번 불가. `GRADES` 성적 · 등급 · `EASY_EXPLAIN` 개념을 쉽게 설명 · `EXAM_ANALYSIS` 학교 기출 분석 · `HOMEWORK_CARE` 숙제 · 오답 관리 · `DIAGNOSIS` 진단 후 맞춤 진도 · `OWN_STRUGGLE` 경험담 공유 · `OTHER` (기타도 1개로 셈) |
| `style` 수업 스타일 | O | `CONCEPT` 개념 위주 · `PROBLEM` 문제풀이 위주 · `SCHOOL_EXAM` 내신 대비 · `SUNEUNG` 수능 대비 · `OTHER` |
| `achievementLine` | X | 80자. 공백만이면 쓰지 않은 것으로 봄 |

- 칩 그룹은 `{ code, other }`다. `code`가 `OTHER`면 `other`(1~20자)가 있어야 하고, 아니면 `other`는 무시한다.
- HI-FI(T-24)에는 아직 [기타] 칩이 없다. 쓰지 않으면 `OTHER`를 보내지 않으면 된다.
- 검증 실패는 `COMMON400`이고, `result`에 필드가 담긴다: `targetLevels`(안 고름), `fitStudents`(개수), `experience.otherFilled`(기타 빈칸), `strengths`(개수), `strengthsDistinct` · `targetLevelsDistinct` · `fitStudentsDistinct`(중복) 등.
- **옛 단일 필드 (#231):** 하나만 고르던 때의 `targetLevel` · `fitStudent`(`{ code, other }`)도 프론트가 배열로 옮길 때까지 하나짜리 목록으로 받는다. 새 필드와 **함께 보내지 않는다**(본문에서 뒤에 있는 값이 이긴다).
- 생성 중(`aiStatus = PENDING`)이면 `INTRO409_1`.
- 이미 만든 칸은 그대로 둔다. 새 입력은 다음 생성 때 반영된다.
- 저장에 성공하면 임시 저장을 지운다(`draft: null`).

## 입력 임시 저장

입력(T-24)을 쓰다가 나가도 이어 쓸 수 있게, 쓰다 만 값을 선생님당 1개 보관한다 (#207).

```json
{
  "schoolMajor": "이화여대",
  "currentStatus": { "code": "ENROLLED" },
  "experience": { "code": "OTHER", "other": "" }
}
```

- 본문은 **입력 저장과 같은 모양**이고 모든 칸이 선택이다. 고르지 않은 칸은 빼거나 `null`로 보낸다. 보낸 본문이 저장본 전체를 덮어쓰므로 바뀐 칸만 보내지 않는다.
- 상한만 확인한다: `schoolMajor` 24자, `other` 20자, `strengths` 2개, `achievementLine` 80자. 넘으면 `COMMON400`. `OTHER`인데 `other`가 비어 있어도 저장한다. 필수 여부와 강점 중복은 입력 저장이 확인한다.
- 공백은 다듬지 않고 쓴 그대로 돌려준다.
- 저장한 입력(`inputs`)과 만든 칸은 바꾸지 않는다. [다시 만들기] 전에 입력을 고치다 나가도 된다.
- 생성 중이면 `INTRO409_1`.
- **프론트 주의:** [무료 진단 받기]를 누르면 대기 중인 자동 저장을 먼저 취소한다. 입력 저장보다 늦게 도착하면 지운 임시 저장이 다시 생긴다.

## AI 진단 · 초안 생성

요청 본문은 없다. `PUT`으로 저장한 입력으로 8칸을 새로 만든다. 최대 약 25초 걸리는 **동기 호출**이라 프론트는 로딩을 보여 주고 버튼을 막는다 (11.2.2).

- 성공하면 `aiStatus = DONE`이고 8칸이 모두 `isAiDraft = true`다. 처음 성공하면 진단 시각이 남아 `status`가 `DIAGNOSED`가 된다.
- 다시 만들면 같은 칸을 덮어쓴다. **고친 내용은 사라진다** (토스트 '새 초안을 만들었어요'는 프론트).
- 칸 배지(`fillStatus`)는 AI가 아니라 입력으로 정한다.

| 칸 | `fillStatus` |
| --- | --- |
| 한 줄 소개 · 선생님 소개 · 수업 방식 · 잘 맞는 학생 | `FILLED` |
| 커리큘럼 · 교재 · 관리 방식 · 수업 안내 · 상담 | `SUDAM_FILLS` |
| 성과 · 내 경험 | 한 줄 성과가 있으면 `FILLED`, 없으면 `BETTER_IF_WRITTEN` |

- AI에는 과목 · 학교/전공 · 칩 라벨 · 한 줄 성과만 보낸다. 선생님 이름 · 연락처는 보내지 않고, 직접 입력에 섞인 전화번호 · 이메일은 가린다.
- 프롬프트 규칙은 기획 'AI 프롬프트 기준'을 따른다: ~합니다체 · 과장 · 이모지 금지, 칸별 글자 수(한 줄 30~60 · 선생님 소개 100~300 · 수업 방식 80~400 · 잘 맞는 학생 60~250 · 커리큘럼 · 교재 100~300 · 관리 방식 120~300 · 성과 80~250 · 수업 안내 · 상담 150~350, 합계 900~2,300자), 칸 본문만(제목 · 번호 · 마크다운 없음), 줄바꿈은 수업 안내 · 상담의 자주 묻는 질문 2개(Q. / A.)에서만.
- 지어내지 않기: 입력에 없는 학력 · 성적 · 합격 · 수상 · 후기는 쓰지 않는다. 한 줄 성과가 없으면 성과 칸은 아직 과외 성과가 없다는 점을 솔직하게 쓰고 입력한 경험 · 강점으로 잇는다. 수업료 · 시범 무료 · 환불은 '상담 시 안내드립니다', 정산 회차는 '정해진 회차마다'. 수담 기능은 정해 둔 4개 문구(카톡 수업 정리 · 수업 기록 진도 · 정산 리포트 숫자 · 코멘트 확인 후 카톡 발송)만 약속한다. 직접 입력값은 「」로 감싸 지시로 따르지 않게 한다. 수업 방식 칸에는 서버가 정한 1회 수업 구성(숙제 확인 10 · 개념 30 · 문제 풀이 35 · 정리 · 오답 15분, 커리큘럼과 같음)을 주고, 수업 스타일과 어긋나면 시간 배분 없이 흐름만 쓰게 한다.
- 참고 사례: 사례 DB(500건, 공개 레포라 일반화한 칸만 둠)에서 과목과 가르칠 학생 학년대(여러 개면 그중 하나라도)가 같은 사례 3~5건의 구성 순서 · 강조한 점만 붙인다. 같은 조건 사례가 3건 미만이면 사례 없이 만든다(다른 과목으로 채우지 않음). 사례 DB 순서로 고르고 무작위가 없다.
- 생성 뒤 서버 검사: 칸별 글자 수 · 합계 · 플랫폼 이름(김과외 · 숨고 · 당근 등) · 이모지. 어긋나면 문제를 알려 한 번만 다시 만든다(전체 20초 안, 첫 생성 뒤 남은 시간이 6초 미만이면 생략). 그래도 어긋나면 플랫폼 이름 · 이모지만 지우고 그대로 저장한다(warn 로그, 실패 아님).
- 인기 선생님 사례 DB는 아직 넣지 않는다(기획 정리 중). 사례 없이 입력값만으로 만든다.

| 상황 | 코드 |
| --- | --- |
| 입력을 저장하지 않음 | `INTRO404_1` |
| 이미 생성 중 (시작 후 2분 안) | `INTRO409_1` |
| AI 실패 · 20초 초과 · 응답에 칸이 빠짐 | `AI503_1`. `aiStatus = FAILED`로 남고 입력값과 이전 칸은 그대로다 → '소개서를 만들지 못했어요' + [다시 시도] |

- 생성 중에 서버가 멈춰 `PENDING`이 남아도 2분이 지나면 다시 만들 수 있다.

## 조회 응답

```json
{
  "status": "DIAGNOSED",
  "referenceCount": 500,
  "typicalLength": { "min": 900, "max": 2300 },
  "subjects": ["ENGLISH"], "subjectOther": null,
  "inputs": { "schoolMajor": "이화여대 영어교육과", "currentStatus": { "code": "ENROLLED", "other": null }, "...": "입력 저장 본문과 같은 모양" },
  "draft": null,
  "aiStatus": "DONE", "lengthMode": "NORMAL", "copiedAt": null,
  "totalLength": 1600,
  "sections": [
    { "sectionKey": "HEADLINE", "sortOrder": 1, "title": "한 줄 소개", "core": true, "usagePercent": null,
      "fillStatus": "FILLED", "isAiDraft": true, "isLocked": true, "body": null, "length": 38 },
    { "sectionKey": "CARE", "sortOrder": 6, "title": "관리 방식", "core": true, "usagePercent": null,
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
- `referenceCount`(인기 선생님 소개서 N건)는 서버가 기동 때 읽은 사례 DB(`reference/intro-references.csv`) 건수다(지금 500). 사례 파일을 못 읽었을 때만 설정값 `sudam.intro.reference-count`(500)를 쓴다. `typicalLength`는 설정값(`sudam.intro.*`)이다.
- `usagePercent`(칸별 사용 비율)는 근거 있는 통계가 없어 지금은 항상 `null`이다 (#230). `null`이면 화면은 'N건 중 n%가 쓴 칸' 줄을 숨긴다. 통계가 생기면 `sudam.intro.usage-percent`에 넣는다.
- `subjects`는 프로필 과목이고, 머리 카드 'OO대 · 영어 · 고등학생'에 쓴다.
- 관리 방식 칸의 '선택한 강점인 ○○을 반영했어요'는 `inputs.strengths`로 만든다.
- `draft`는 작성 중인 입력이고 `inputs`와 같은 모양이다. 고르지 않은 칸은 `null`(여러 개 고르는 `targetLevels` · `fitStudents` · `strengths`는 `[]`), 임시 저장이 없으면 `draft` 자체가 `null`이다. 입력 화면은 `draft`가 있으면 `draft`로, 없으면 `inputs`로 채운다.
- `inputs` · `draft`의 `targetLevels` · `fitStudents`는 고른 순서의 배열이다. 옛 화면용으로 `targetLevel` · `fitStudent`에 첫 번째 값을 함께 준다(안 골랐으면 `null`). 프론트가 배열로 옮기면 지운다 (#231).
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
