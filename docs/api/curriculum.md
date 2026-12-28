# API — 커리큘럼

> 공통 규칙 · 응답 형식 · 성공/에러 코드: [README](./README.md) · 테이블: [ERD 첫 과외 준비](../erd/prep.md)

첫 과외 준비 ③ 커리큘럼 (11.4). 흐름은 상담 학생 저장(T-26, [consult.md](./consult.md)) → [커리큘럼 초안 받기] → 초안 화면(T-27) → 고치기 → [이 커리큘럼으로 과외 만들기]다. 상담 학생 1명당 커리큘럼 1개이고, [다시 만들기]는 같은 커리큘럼을 덮어쓴다.

**아직 없는 것:**
- 상담 단계(과외 만들기 전) 수업 계획서 링크 · 계획서 캘린더 구독(PLAN): 디자인 · 데모에 없어 만들지 않았다. 계획서는 과외에 연결된 학부모 링크(L-07)에서 보인다(아래 '수업 계획서').

| 메서드 | 경로 | 코드 | 설명 |
| --- | --- | --- | --- |
| `POST` | `/api/v1/consult-students/{consultStudentId}/curriculum` | `CURRICULUM200_1` | 초안 받기 · 다시 만들기 · (승인 후) 커리큘럼 받기 |
| `GET` | `/api/v1/curricula/{curriculumId}` | `CURRICULUM200_2` | 커리큘럼 보기 (T-27 · 학생 상세) |
| `PATCH` | `/api/v1/curricula/{curriculumId}` | `CURRICULUM200_3` | 주교재 선택 · 기간별 계획 고치기 |
| `POST` | `/api/v1/curricula/{curriculumId}/handoff` | `CURRICULUM200_4` | [이 커리큘럼으로 과외 만들기]: 넘긴 시각 + 미리 채움 값 |
| `POST` | `/api/v1/curricula/{curriculumId}/tutoring-link` | `CURRICULUM200_5` | 이미 과외 중인 학생의 커리큘럼을 그 과외에 연결 |

초안 받기 · 보기 · 고치기 · 기존 과외에 연결은 성공하면 아래 **커리큘럼 응답**을 돌려준다. 넘기기는 아래 '과외로 넘기기' 응답이다.

## 초안 받기 · 다시 만들기

요청 본문은 없다. 상담 학생에 저장된 값으로 만든다. 프론트는 [커리큘럼 초안 받기]를 누르면 상담 학생을 먼저 저장(`POST` / `PATCH /consult-students`)한 뒤 이 API를 부른다. 최대 약 25초 걸리는 **동기 호출**이라 로딩을 보여 주고 버튼을 막는다.

- **이용권 (11.5.3):** 처음 생성이 **성공했을 때만** 이용권 1개를 쓴다. 만료가 가장 가까운 것부터 쓰고 '사용함 · 학생 이름'이 된다. 실패하면 차감하지 않는다.
- **다시 만들기:** 같은 학생이면 이용권을 더 쓰지 않는다. 최신 상담 학생 값으로 다시 계산하고, **고친 내용은 사라진다**(토스트 '새 초안을 만들었어요'는 프론트). 과외로 만든 뒤에는 다시 만들 수 없다(409_2).
- 숫자는 규칙으로 정하고, AI는 단계 이름 · 내용 · 교재 후보만 쓴다.
  - 규칙으로 정하는 것: 주 수 · 총 회차 · 요일 · 시간 · 정산 · 단계 기간 · 한 번 수업 · 메모 반영
  - 계산 규칙은 아래 '계산 규칙'에 있다.
- AI에는 학생 이름 · 선생님 이름을 보내지 않는다. 상담 메모는 학생 이름을 '학생'으로, 전화번호 · 이메일을 `***`로 가려 보낸다. 목표별 기본 틀 · 교재 기본표 · 1회 수업 구성과 함께, 인기 선생님 커리큘럼 사례 DB(`reference/curriculum-references.csv`, 500건, 일반화한 칸만)에서 과목 · 학년대('중2' → 중)가 같고 단계 구성이 있는 사례 3건을 '참고 사례'(목표 · 단계 구성 · 사용 교재 이름 · 1회 수업 구성)로 붙인다. 3건 미만이면 붙이지 않는다. 교재 DB가 없어서 사례 DB '사용 교재'의 과목별 교재 이름(많이 쓰인 순 10개)을 '교재 후보'로 주고, 교재는 후보 · 기본표 안에서만 고르게 한다. 교재 내용 · 목차는 다루지 않는다.
- 생성 뒤 서버 검사: 플랫폼 이름 · 이모지, 교재가 후보 · 기본표 밖인지. 어긋나면 한 번만 다시 만들고(전체 20초 안), 그래도 어긋나면 금지어를 지우고 목록 밖 교재는 기본표 교재로 바꿔 저장한다(실패 아님).
- AI가 쓴 단계 이름 · 내용 · 진도 · 교재의 쉼표 뒤가 붙어 있으면 한 칸 띄워 저장한다 ('진단,개념' → '진단, 개념'). 숫자 쉼표('1,000')는 그대로 둔다.

| 상황 | 코드 | 화면 |
| --- | --- | --- |
| 상담 학생이 없음 · 남의 학생 | `CONSULT404_1` | |
| 쓸 이용권이 없음 | `CURRICULUM402_1` | 커리큘럼 이용권 결제(T-31) + 토스트 '커리큘럼은 커리큘럼 이용권으로 받아요' |
| 이용권 결제(이용권 · 묶음)가 입금 확인 중 | `CURRICULUM402_2` | 토스트 '입금 확인 중이에요 · 확인되면 커리큘럼을 받을 수 있어요' (이동 없음) |
| 이미 만드는 중 (시작 후 2분 안) | `CURRICULUM409_1` | |
| 과외로 만든 뒤 다시 만들기 | `CURRICULUM409_2` | |
| AI 실패 · 20초 초과 · 응답 해석 실패 | `AI503_1` | [다시 시도]. 이용권 차감 없음, 이전 내용 유지 |

- 결제 화면으로 갈 때 `POST /payment-requests`에 `consultStudentId`를 함께 보내면, 승인 후 [커리큘럼 받기]가 그 학생으로 이 API를 부를 수 있다 ([payment.md](./payment.md)).

## 커리큘럼 응답

```json
{
  "curriculumId": 30, "consultStudentId": 12, "tutoringId": null, "targetTutoringId": null,
  "studentName": "박도윤", "gradeLabel": "중2", "subjectName": "수학",
  "goalLine": "중위권 → 12월 기말고사 내신 대비",
  "periodLabel": "3개월", "frequencyLabel": "주 2회",
  "totalWeeks": 12, "lessonsPerWeek": 2, "minutesPerLesson": 90, "totalLessons": 24,
  "aiStatus": "DONE", "isAiDraft": true, "readOnly": false,
  "progressUnit": "SECTION",
  "textbooks": [
    { "textbookId": 11, "name": "개념원리 중2", "role": "MAIN_CANDIDATE", "isSelected": true },
    { "textbookId": 12, "name": "RPM 중2", "role": "MAIN_CANDIDATE", "isSelected": false },
    { "textbookId": 13, "name": "쎈 중2", "role": "SUB", "isSelected": false }
  ],
  "stages": [
    { "sortOrder": 1, "periodLabel": "1~2주", "weeks": 2, "name": "진단과 개념", "content": "진단 테스트로 약한 단원 찾기, 시험 범위 개념 정리", "progressText": "개념원리 중2 1~2단원" }
  ],
  "lessonStructure": [
    { "part": "숙제 확인", "minutes": 10 }, { "part": "개념", "minutes": 30 },
    { "part": "문제 풀이", "minutes": 35 }, { "part": "정리 · 오답", "minutes": 15 }
  ],
  "suggestion": { "days": ["수", "토"], "startTime": "18:00", "endTime": "19:30", "settlementLessons": 8, "paymentTiming": "PREPAID", "feeExample": 360000 },
  "memoReflections": ["12월 기말고사까지 남은 기간에 맞춰 진도를 거꾸로 짰어요"],
  "generatedAt": "2026-12-16T15:00:00", "contentUpdatedAt": null
}
```

| 필드 | 설명 |
| --- | --- |
| `studentName` | 학생 이름. 과외에 연결됐으면 과외 학생 이름(과외 만들기에서 바꾼 이름), 아니면 상담 학생 이름 |
| `goalLine` | 제목 한 줄 '성적 → (시험) 목표'. 목표를 여러 개 골랐으면 고른 순서대로 ' · '로 잇는다 |
| `periodLabel` · `frequencyLabel` · `minutesPerLesson` · `totalLessons` | '3개월 · 주 2회 · 1회 90분 · 총 24회' |
| `readOnly` | 과외로 만들었으면 `true`. 제목 '커리큘럼', [다시 만들기] · [이 커리큘럼으로 과외 만들기] 대신 [학부모님께 수업 계획서 다시 보내기] |
| `targetTutoringId` | 이미 과외 중인 학생용이면 그 과외(수업 중일 때만). 값이 있고 `tutoringId`가 `null`이면 [이 커리큘럼으로 과외 만들기] 대신 연결 버튼을 보인다 |
| `isAiDraft` | 'AI 추천' · 안내 문구 표시. 고치면 `false` |
| `textbooks[]` | 주교재 후보 2개(`MAIN_CANDIDATE`, `isSelected`가 고른 것) + 부교재 1개(`SUB`). 처음에는 첫 후보를 고른 상태 |
| `progressUnit` | 진도 단위. 영어 `UNIT`(Unit), 그 밖 `SECTION`(단원) |
| `stages[]` | 기간별 계획. 보통 4단계, 총 4주 미만이면 주 수만큼 |
| `lessonStructure[]` | 수업 타임라인 (합계 90분) |
| `suggestion` | 수업 일정 제안 · 과외 만들기 미리 채움 값. `feeExample` = 정산 회차 × 회당 단가(설정값 45,000원) |
| `memoReflections[]` | 상담 메모 반영 (✓ 목록). 빈 배열이면 '상담 메모를 넣으면 더 맞춘 계획이 나와요' |
| `contentUpdatedAt` | 선생님이 마지막으로 고친 시각. 고친 적 없으면 `null` |

- 한 번도 생성에 성공하지 못한 커리큘럼(처음 생성 실패)은 없는 것으로 본다(`CURRICULUM404_1`). 상담 학생 응답의 `curriculumId`도 `null`이다.
- 상담 메모 원문은 담지 않는다.

## 고치기

```json
{ "mainTextbookId": 12, "stages": [ { "sortOrder": 1, "content": "진단 테스트 두 번, 개념 정리" } ] }
```

- 보낸 것만 바꾼다. 둘 다 선택이다.
- 주교재를 바꾸면 단계 `content` · `progressText`에 쓰인 이전 주교재 이름을 새 이름으로 바꾼다 (같은 요청의 단계 내용 수정은 그 뒤에 적용).
- 단계 `content`가 비었거나 공백이면 이전 내용을 그대로 둔다 (11.4.2 '내용을 모두 지움 → 이전 내용 유지'). 앞뒤 공백은 지운다. 200자 이내.
- 무엇이든 바뀌면 `isAiDraft`가 `false`가 되고 `contentUpdatedAt`이 남는다. 바뀐 것이 없으면 그대로다.
- **과외로 만든 뒤에도 고칠 수 있다** (데모 기준). 수업 계획서의 '선생님이 계획을 수정했어요'는 `contentUpdatedAt`으로 판단한다(계획서 작업).

| 상황 | 코드 |
| --- | --- |
| 단계 200자 초과 · 단계 순서 없음 · 5개 이상 | `COMMON400` |
| 부교재 · 다른 커리큘럼의 교재 · 없는 단계 | `CURRICULUM400_1` |
| 없음 · 남의 것 | `CURRICULUM404_1` |
| 생성 중 | `CURRICULUM409_1` |

## 계산 규칙 (11.4.1, 데모와 같음)

| 항목 | 규칙 |
| --- | --- |
| 총 회차 | 주 수 × 주 n회 (기간 · 횟수는 상담 학생의 계산값) |
| 요일 | 주 1회 수 / 2회 수 · 토 / 3회 월 · 수 · 금 / 4회 월~목 / 5회 월~금 / 6회 월~토 / 7회 매일 |
| 시간 | 18:00–19:30 (한 번 90분) |
| 정산 | min(8, 주 n회 × 4)회차마다 · 선불 |
| 단계 기간 | 17% · 40% · 25% · 나머지. 앞 세 단계 max(1, 반올림), 마지막은 남은 주(1주 미만이면 앞 단계에서 1주씩 덜어냄). 4주 미만이면 1주씩 주 수만큼 |
| 단계 틀 | 내신: 진단과 개념 / 유형 훈련 / 기출과 서술형 / '{시험} 직전' · 수능: 기초 점검 / 유형별 기출 / 실전 연습 / 약점 보완 · 선행: 다음 학기 개념 / 기본 문제 / 응용 문제 / 정리 테스트 · 기초: 이전 학년 복습 / 지금 진도 개념 / 기본 문제 반복 / 자신감 쌓기 (AI가 학생에 맞게 다듬음) |
| 한 번 수업 | 숙제 확인 10 · 개념 30 · 문제 풀이 35 · 마지막 15분 (메모에 '실수' → 실수 점검, '독해' → 시간 재고 독해, 아니면 정리 · 오답) |
| 메모 반영 | '실수' · '숙제'+'많' · 다가오는 시험 · '독해' · 'n등급' 키워드별 문구. '실수'는 '실수가 많다고 하셨어요 → …'이고, '계산 실수'라는 말은 수학이면서 메모에 '계산'이 있을 때만 쓴다 |
| 교재 기본표 | 수학 개념원리 · 쎈 · RPM / 영어 고등 수능특강 영어 · Grammar Zone 기본 · 리딩튜터 기본, 초 · 중 리딩튜터 입문 · Grammar Zone 입문 · 리딩튜터 기본 / 국어 개념 국어 · 비문학 독해 · 문학 독해 / 과학 오투 · 완자 · 하이탑 / 그 밖 'OO 기본서 · 문제집 · 실전서'. 영어가 아니면 이름 뒤에 학년. AI가 주교재를 덜 주면 이 표로 채운다 |

## 과외로 넘기기 (11.4.3)

[이 커리큘럼으로 과외 만들기]를 누르면 부른다. 요청 본문은 없다.

- 처음 한 번 넘긴 시각(`handed_off_at`)을 남긴다 → 과외를 저장하지 않고 나가면 준비 카드 ④가 과외 만들기를 다시 시작한다(③은 커리큘럼을 받을 때 이미 완료, #213). 여러 번 불러도 같은 값이고 시각은 처음 것을 유지한다(과외 만들기 중간에 나갔다가 준비 카드 ④에서 다시 시작).
- 응답은 과외 만들기(`POST /api/v1/tutorings`) 요청과 **같은 모양**이다. 1~4단계에 미리 채우고(모두 고칠 수 있음, 안내 '커리큘럼에서 학생 정보, 교재, 요일을 채워 두었어요.'), 저장할 때 `curriculumId`를 함께 보낸다.

```json
{
  "curriculumId": 30, "consultStudentId": 12,
  "student": { "name": "박도윤", "gradeLevel": 8, "gradeOther": null, "subjects": ["MATH"], "subjectOther": null },
  "textbooks": [
    { "name": "개념원리 중2", "progressUnit": "SECTION", "customUnitLabel": null, "startPosition": 1 },
    { "name": "쎈 중2", "progressUnit": "SECTION", "customUnitLabel": null, "startPosition": 1 }
  ],
  "schedules": [ { "dayOfWeek": 3, "startTime": "18:00", "endTime": "19:30" }, { "dayOfWeek": 6, "startTime": "18:00", "endTime": "19:30" } ],
  "policy": { "settlementSessionCount": 8, "paymentTiming": "PREPAID", "tuitionFee": 360000 },
  "account": null
}
```

| 필드 | 설명 |
| --- | --- |
| `student` | 상담 학생 이름 · **지금** 학년(해가 바뀌면 오른 학년, 최대 12) · 과목. 기타 입력은 과외 만들기 제약(10자)에 맞춰 자른다 |
| `textbooks` | 고른 주교재 + 부교재 (데모와 같이 2권), 진도 단위 Unit/단원, 시작 1 |
| `schedules` | 제안 요일(1 월 ~ 7 일) × 18:00–19:30 |
| `policy` | 정산 회차 · 선불 · 수업료 예시(정산 × 회당 단가). 4 · 8회차면 유형 칩, 아니면 '직접 정하기'는 프론트 표시다 |
| `account` | 지난 과외 입금 계좌(`GET /tutorings/last-account`와 같음). 첫 과외면 `null` |

| 상황 | 코드 |
| --- | --- |
| 없음 · 남의 것 · 생성 전 | `CURRICULUM404_1` |
| 이미 과외로 만듦 | `CURRICULUM409_3` |
| 생성 중 | `CURRICULUM409_1` |
| 이미 과외 중인 학생용(`targetTutoringId` 있음) | `CURRICULUM409_5` |

**저장 (`POST /api/v1/tutorings` + `curriculumId`)** — 같은 트랜잭션에서 커리큘럼 · 상담 학생에 과외를 연결한다([tutoring.md](./tutoring.md)).
- 연결 뒤: 상담 학생은 고칠 수 없고(`CONSULT409_1`), 커리큘럼은 다시 만들 수 없다(`CURRICULUM409_2`). 커리큘럼 [고치기]는 계속 된다.
- 커리큘럼 응답의 `tutoringId` · `readOnly=true`, 학생 상세 `curriculum` 카드, 준비 카드 ④ 완료, 과외 만들기 응답 `hasPlan=true`.
- 잠금 순서는 프로필 → 상담 학생 → 커리큘럼 → 과외다. 커리큘럼 생성 완료도 프로필을 먼저 잠근다.

## 기존 과외에 연결 (7.2.3)

이미 과외 중인 학생의 커리큘럼은 새 과외를 만들지 않고 그 과외에 연결한다.

1. 학생 상세 [학생 정보로 커리큘럼 받기] → `POST /consult-students`에 `tutoringId`를 함께 보낸다([consult.md](./consult.md)).
2. 이용권이 없으면 결제로 간다. 입금 확인을 기다리는 동안 학생 상세 `curriculumDraft.consultStudentId`로 입력을 이어 간다([tutoring.md](./tutoring.md)).
3. 초안을 받으면 학생 상세 `curriculum`에 바로 보인다(`linked: false`). 고치기 · 다시 만들기를 할 수 있고 **학부모에게는 아직 보이지 않는다**.
4. 선생님이 확인하고 `POST /api/v1/curricula/{curriculumId}/tutoring-link`를 부르면 연결된다. 요청 본문은 없고 응답은 커리큘럼 응답이다(`tutoringId` 있음, `readOnly: true`).

- 연결하면 학부모 링크에 수업 계획서가 보이고, 다시 만들 수 없다(`CURRICULUM409_2`). 고치기는 계속 된다. 생성하자마자 연결하지 않는 것은 이 때문이다.
- 과외의 교재 · 일정 · 수업료는 바뀌지 않는다.
- 과외 하나에 준비 중인(연결 전) 상담 학생은 하나만 둔다. 더 저장하면 `CONSULT409_3`이라 같은 과외에 이용권을 두 번 쓰지 않는다. 초안이 마음에 안 들면 고치거나 다시 만든다(이용권 추가 차감 없음).
- 이 커리큘럼으로는 새 과외를 만들 수 없다(`handoff` · `POST /tutorings` 모두 `CURRICULUM409_5`). 같은 학생의 과외가 두 개 생기지 않게 한다. 그 과외가 끝난 뒤에는 만들 수 있다.

| 상황 | 코드 |
| --- | --- |
| 없음 · 남의 것 · 생성 전 | `CURRICULUM404_1` |
| 기존 과외용이 아님 · 그 과외가 끝남 | `CURRICULUM404_2` |
| 생성 중 | `CURRICULUM409_1` |
| 이미 연결한 커리큘럼 (두 번 누름 포함) | `CURRICULUM409_3` |
| 그 과외에 다른 커리큘럼이 연결됨 | `CURRICULUM409_4` |

## 수업 계획서 (9.2.5 · 11.4.4)

- 학부모는 초대 카톡의 [수업 계획서 보기]로 L-07(`GET /api/v1/links/{token}`)을 연다. 커리큘럼으로 만든 과외면 응답의 `plan`에 기간 · 목표 · 교재 · 단계별 계획 · 선생님 한 줄 소개 · 수정 시각이 담긴다 ([link.md](./link.md)).
- [학부모님께 수업 계획서 다시 보내기]: `POST /api/v1/shares` `{ "kind": "LESSON_PLAN", "sourceId": curriculumId, "participantId": 학부모 }` → 카카오 공유 창 → [보냈어요] ([share.md](./share.md)).
- 과외를 만들거나 연결한 뒤 고치면(`contentUpdatedAt`) 계획서에 '선생님이 계획을 수정했어요'가 보인다.

