# API — 상담 학생 정보

> 공통 규칙 · 응답 형식 · 성공/에러 코드: [README](./README.md) · 테이블: [ERD 첫 과외 준비](../erd/prep.md#consult_students-상담-학생-정보)

첫 과외 준비 ② '학생 정보 넣기'(11.3.1, 피그마 T-26). 상담에서 들은 내용을 저장하고, 이 값으로 커리큘럼 초안을 만든다.

[커리큘럼 초안 받기]를 누르면 프론트가 먼저 이 API로 저장한다. 이미 저장한 학생이면 `PATCH`로 고친다. 그다음에 커리큘럼 초안을 부른다. 저장과 초안을 나눈 이유는 결제 화면에 다녀와도 입력값이 남게 하기 위해서다.

커리큘럼 초안 · 이용권 사용(11.4.1 · 11.5.3)은 [curriculum.md](./curriculum.md)다. 응답의 `curriculumId`는 이 학생으로 한 번이라도 생성에 성공한 커리큘럼이다(처음 생성이 실패했으면 `null`).

**아직 없는 것:**

- 상담 학생 목록(P1, 디자인 없음)

| 메서드 | 경로 | 코드 | 설명 |
| --- | --- | --- | --- |
| `POST` | `/api/v1/consult-students` | `CONSULT201_1` | 저장. **`Idempotency-Key` 헤더 필수** |
| `GET` | `/api/v1/consult-students/{consultStudentId}` | `CONSULT200_2` | 다시 열기 (칩 · 입력칸 채우기) |
| `PATCH` | `/api/v1/consult-students/{consultStudentId}` | `CONSULT200_3` | 수정 (전체 덮어쓰기, 본문은 저장과 같음) |
| `POST` | `/api/v1/consult-students/memo-extractions` | `CONSULT200_4` | 상담 카톡 캡처에서 상담 메모 텍스트 추출 (multipart, 저장 안 함) |

## 저장 · 수정 본문

```json
{
  "studentName": "이도윤",
  "gradeLevel": 10, "gradeOther": null,
  "subject": "ENGLISH", "subjectOther": null,
  "currentLevel": { "code": "MIDDLE" },
  "goals": [ { "code": "SCHOOL_EXAM" }, { "code": "SUNEUNG" } ],
  "upcomingExam": "12월 기말고사",
  "period": { "code": "OTHER", "other": "2개월" },
  "frequency": { "code": "W2" },
  "consultMemo": "어머님: 실수가 많아요. 숙제는 너무 많으면 안 해요.",
  "tutoringId": null
}
```

| 필드 | 필수 | 코드 · 제약 |
| --- | --- | --- |
| `studentName` | O | 1~10자, 이모지 불가 (#230). 앞뒤 공백은 지워 저장 |
| `gradeLevel` · `gradeOther` | O | 6~12 = 초6~고3, `0` = 기타 → `gradeOther` 1~20자 필수 |
| `subject` · `subjectOther` | O | `ENGLISH` · `MATH` · `KOREAN` · `SCIENCE` · `SOCIAL` · `OTHER` → `subjectOther` 1~20자 필수 |
| `currentLevel` 현재 성적 | O | `TOP` 상위권 · `UPPER_MIDDLE` 중상위권 · `MIDDLE` 중위권 · `LOWER` 하위권 · `OTHER` |
| `goals` 목표 | O | 1개 이상, 고른 순서, 같은 코드 두 번 불가. `SCHOOL_EXAM` 내신 대비 · `SUNEUNG` 수능 대비 · `ADVANCE` 선행 · `BASICS` 기초 다지기 · `OTHER` |
| `upcomingExam` 다가오는 시험 | | 0~50자 |
| `period` 기간 | O | `M1` 1개월 · `M3` 3개월 · `M6` 6개월 · `Y1` 1년 · `OTHER` |
| `frequency` 수업 횟수 | O | `W1` 주 1회 · `W2` 주 2회 · `W3` 주 3회 · `OTHER` |
| `consultMemo` 상담 메모 | | 0~2,000자. **학부모 · 학생에게 공유하지 않는다**. 이모지를 쓸 수 있다 |

- 칩 그룹(`{code, other}`)은 `OTHER`를 고르면 `other`(1~20자)를 반드시 채운다. 공백만이면 400이다. 칩을 고르면 `other`는 버린다.
- 커리큘럼 단계의 기본 틀은 **먼저 고른 목표**로 정하고, 제목 한 줄과 AI에는 고른 목표를 모두 쓴다.
- **옛 단일 필드 (#231):** 하나만 고르던 때의 `goal`(`{ code, other }`)도 프론트가 배열로 옮길 때까지 하나짜리 목록으로 받는다. `goals`와 **함께 보내지 않는다**(본문에서 뒤에 있는 값이 이긴다). 수정은 전체 덮어쓰기라 `goal`로 보내면 나머지 목표가 지워진다.
- 학년 · 과목도 기타가 아니면 `gradeOther` · `subjectOther`를 버린다.
- 학년은 저장한 학년도(3월 시작)를 함께 남긴다. 그래서 해가 바뀌면 다시 열 때 한 학년 오른다(과외 학년과 같은 규칙).
- 기간 · 횟수는 커리큘럼 계산용 숫자로도 저장한다.

| 기간 · 횟수 | 계산 |
| --- | --- |
| 기간 칩 | 1개월 4주 · 3개월 12주 · 6개월 24주 · 1년 48주 |
| 기간 기타 | 숫자와 단위를 읽는다: 'n개월'(n달) → n×4, 'n주' → n, 'n년' → n×48. 못 읽거나 1~96주 밖이면 12주 |
| 횟수 칩 | 주 1~3회 |
| 횟수 기타 | 처음 나오는 숫자를 읽는다('주 4회' → 4). 못 읽거나 1~7 밖이면 주 2회 |

- `tutoringId`(선택): **이미 과외 중인 학생**의 커리큘럼이면 그 과외 ID를 보낸다(학생 상세 [학생 정보로 커리큘럼 받기], 7.2.3). 내 수업 중 과외여야 하고(`CONSULT404_3`), 이미 커리큘럼이 연결된 과외(`CONSULT409_2`)나 이미 준비 중인 과외(`CONSULT409_3`)면 받지 않는다. 저장할 때만 쓰고 `PATCH`에서는 무시한다. 새 학생이면 보내지 않는다.
  - 이 값이 있으면 받은 커리큘럼이 바로 학생 상세에 보이고, 선생님이 확인한 뒤 그 과외에 연결한다([curriculum.md](./curriculum.md) '기존 과외에 연결').
  - `CONSULT409_3`: 같은 과외용으로 저장했지만 아직 연결하지 않은 상담 학생이 있다. 이용권을 상담 학생마다 쓰므로 하나만 둔다. 새로 저장하지 말고 학생 상세(`GET /tutorings/{tutoringId}`)를 다시 조회해 이어 간다.
    - 커리큘럼을 받기 전: `curriculumDraft.consultStudentId`의 상담 학생을 연다(수정은 `PATCH`).
    - 받은 뒤: `curriculum.curriculumId`의 커리큘럼을 연다. 고치기 · [다시 만들기]는 이용권을 더 쓰지 않는다.

### 저장 · 수정 응답

```json
{ "consultStudentId": 12, "curriculumId": null, "readOnly": false, "updatedAt": "2026-12-14T20:50:00" }
```

- 저장 직후 화면이 커리큘럼으로 넘어가므로 폼 값은 다시 내려주지 않는다. 다시 채울 때는 조회 API를 쓴다.
- 같은 `Idempotency-Key`로 다시 보내면 새로 저장하지 않고 첫 응답을 그대로 돌려준다(헤더 `Idempotent-Replayed: true`).
- 수정해도 이미 받은 커리큘럼은 바뀌지 않는다. 반영하려면 커리큘럼 [다시 만들기]를 쓴다(이용권 추가 차감 없음, [curriculum.md](./curriculum.md)).

## 조회 응답

```json
{
  "consultStudentId": 12,
  "studentName": "이도윤",
  "gradeLevel": 10, "gradeOther": null, "gradeLabel": "고1",
  "subject": "ENGLISH", "subjectOther": null, "subjectName": "영어",
  "currentLevel": { "code": "MIDDLE", "other": null, "label": "중위권" },
  "goals": [
    { "code": "SCHOOL_EXAM", "other": null, "label": "내신 대비" },
    { "code": "SUNEUNG", "other": null, "label": "수능 대비" }
  ],
  "goal": { "code": "SCHOOL_EXAM", "other": null, "label": "내신 대비" },
  "upcomingExam": "12월 기말고사",
  "period": { "code": "OTHER", "other": "2개월", "label": "2개월" },
  "frequency": { "code": "W2", "other": null, "label": "주 2회" },
  "periodWeeks": 8, "lessonsPerWeek": 2,
  "consultMemo": "어머님: 실수가 많아요. 숙제는 너무 많으면 안 해요.",
  "curriculumId": null, "tutoringId": null, "targetTutoringId": null, "readOnly": false,
  "createdAt": "2026-12-14T20:50:00", "updatedAt": "2026-12-14T21:03:00"
}
```

| 필드 | 설명 |
| --- | --- |
| `gradeLevel` · `gradeOther` | 저장한 칩 값 그대로(칩을 다시 고를 때 쓴다) |
| `gradeLabel` | 오늘 기준 학년 라벨. 학년도가 바뀌면 오른다. 고3을 넘기면 '졸업', 기타면 입력값 |
| `subjectName` | 과목 표시 이름. 기타면 입력값 |
| `goals` · `goal` | 고른 순서의 목표 배열. `goal`은 옛 화면용 첫 번째 값이고 프론트가 배열로 옮기면 지운다 (#231) |
| `currentLevel` · `goals[]` · `period` · `frequency` | `code`(칩), `other`(기타 입력값, 칩이면 null), `label`(화면 문구, 기타면 입력값) |
| `periodWeeks` · `lessonsPerWeek` | 위 계산값 |
| `curriculumId` | 받은 커리큘럼. 값이 있으면 하단 버튼을 [커리큘럼 보기]로 바꾼다. 생성에 성공한 커리큘럼이 없으면 null |
| `tutoringId` · `readOnly` | 과외로 만들었거나 기존 과외에 연결했으면 값 · `true`(수정 불가) |
| `targetTutoringId` | 이미 과외 중인 학생용이면 그 과외. 그 과외가 끝났거나 새 학생이면 null |

| 상황 | HTTP | code |
| --- | --- | --- |
| 필수 누락 · 학년 범위 밖 · 기타 빈칸 · 길이 초과 | 400 | `COMMON400` (`result`에 필드별 메시지) |
| 저장에 멱등 키가 없거나 UUID가 아님 | 400 | `IDEMPOTENCY400_1` |
| 없거나 지웠거나 내 상담 학생이 아님 | 404 | `CONSULT404_1` |
| 선생님 프로필 없음 (저장) | 404 | `CONSULT404_2` |
| `tutoringId`가 내 수업 중 과외가 아님 (저장) | 404 | `CONSULT404_3` |
| 과외로 만든 뒤 수정 | 409 | `CONSULT409_1` |
| `tutoringId`의 과외에 이미 커리큘럼이 연결됨 (저장) | 409 | `CONSULT409_2` |
| `tutoringId`의 과외용으로 준비 중인(연결 전) 상담 학생이 있음 (저장) | 409 | `CONSULT409_3` |

- 준비 카드 ②의 `target.consultStudentId`(마지막으로 넣은 상담 학생)로 T-26을 다시 연다 ([onboarding.md](./onboarding.md)).
- 탈퇴하면 그 선생님의 상담 학생 정보를 지운다 (학생 이름 · 상담 메모).

## 상담 카톡 캡처로 채우기

T-26 상담 메모 옆 [상담 카톡 캡처로 채우기]. 캡처 이미지를 AI(OpenAI 비전, `sudam.ai.openai.model`)로 읽어 **상담 내용만 뽑고 개인정보는 빼서** 돌려준다. **저장하지 않는다** — 프론트가 받은 `text`를 메모란에 넣고, 저장은 위 저장 · 수정 API가 한다.

`POST /api/v1/consult-students/memo-extractions` · `Content-Type: multipart/form-data` · 선생님 로그인 필요 · 멱등 키 없음(저장하지 않으므로)

| 파트 | 필수 | 제약 |
| --- | --- | --- |
| `image` | O | PNG · JPEG, 5MB 이하. 형식은 Content-Type · 확장자가 아니라 **파일 앞 바이트**로 판정한다 |

```json
{
  "isSuccess": true,
  "code": "CONSULT200_4",
  "message": "캡처에서 상담 메모 텍스트를 성공적으로 추출했습니다.",
  "result": { "text": "학부모: 학생이 서울중 2학년인데 영어 문법이 약해요\n학부모: 학생이 실수가 많아요\n선생님: 주 2회 화목 6시 어떠세요?" }
}
```

- 상담에 필요한 내용(학교 이름 · 학년 · 과목, 성적 · 실력, 진도 · 교재, 약한 부분 · 고민, 목표, 다가오는 시험, 희망 요일 · 시간 · 횟수, 수업 방식 요청, 학원 · 과외 경험)만 뽑는다. 인사 · 맞장구 · 잡담 · 보낸 시각 · 읽음 숫자 · 상단 UI 글자는 뺀다.
- 뽑은 문장은 원문 표현 그대로 두고(요약 · 꾸밈 없음), 대화 순서대로 `학부모: …` · `학생: …` · `선생님: …` 한 줄씩이다. 오른쪽(내가 보낸) 말풍선은 `선생님`이다.
- **기준: 수업 준비에 필요한 것만 남기고, 사람을 특정하거나 연락 · 결제에 쓰이는 정보는 뺀다.** 이름(카톡 표시 이름 · 실명 · 별명 · '도윤이' 같은 조사 붙은 이름)은 `학부모` · `학생` · `선생님`으로 바꾸고, 전화번호 · 이메일 · 주소 · 계좌 · 결제 정보 · 생년월일 · 카톡 ID는 뺀다(프롬프트). AI가 찾아 적은 이름 · 지울 정보가 글에 남아 있으면 서버(`ConsultMemoMasker`)가 이름은 역할 이름으로, 나머지는 `***`로 바꾸고, 계좌번호 · 전화번호 · 이메일 모양도 `***`로 가린다. 학교 이름은 내신 대비에 필요해 그대로 둔다(학년 · 과목 · 성적도 같다).
- AI가 읽은 글이라 틀린 글자나 덜 지워진 이름이 있을 수 있다. 프론트는 자동으로 저장하지 않고, 메모란에서 선생님이 확인 · 수정한 뒤 저장하게 한다.
- 앞뒤 공백을 지운다. 상담 메모 상한(2,000자)을 넘으면 앞에서부터 2,000자까지만 준다(이모지를 반으로 가르지 않는다). 메모란에 이미 글이 있을 때 덮어쓸지 이어 붙일지는 프론트가 정한다.
- 응답은 AI 호출 때문에 보통 3~6초(최대 50초) 걸린다.
- 캡처 원본(실명 · 연락처가 있을 수 있다)은 읽기 위해 OpenAI로 전송된다. 이미지는 가리지 못한 채 전송된다. OpenAI는 API 데이터를 학습에 쓰지 않지만 오남용 확인용으로 최대 30일 보관할 수 있다(법령 · 보안상 예외 있음). 요청에는 `store: false`를 넣는다.
- 서버는 이미지와 뽑은 글을 DB · 로그에 남기지 않는다(로그는 형식 · 바이트 크기 · 글자 수만). 앱은 업로드를 메모리에서만 처리한다(`file-size-threshold` = `max-file-size`). 앞단 Nginx는 요청을 받는 동안 본문을 임시 파일로 둘 수 있고, 요청이 끝나면 지운다.

| 상황 | HTTP | code |
| --- | --- | --- |
| `image` 파트 없음 · 빈 파일 · PNG/JPEG 아님 | 400 | `CONSULT400_1` |
| 캡처에서 상담 내용을 찾지 못함 | 400 | `CONSULT400_2` |
| 5MB 초과 | 413 | `COMMON413` |
| multipart가 아님 | 415 | `COMMON415` |
| AI 호출 실패 · 시간 초과 · 응답 해석 실패 | 503 | `AI503_1` |
