# API — 온보딩 (가입 단계 · 첫 과외 준비)

> 공통 규칙 · 응답 형식 · 성공/에러 코드: [README](./README.md) · 테이블: [ERD 계정](../erd/account.md) · [ERD 첫 과외 준비](../erd/prep.md)

가입 마지막 단계(1.1.5, T-23)와 첫 과외 준비(11.1.1 준비 카드 · 11.1.2 준비 중 홈 · 탭 잠금, T-29). 잠금 · 단계 완료는 저장하지 않고 조회할 때 계산한다.

| 메서드 | 경로 | 코드 | 설명 |
| --- | --- | --- | --- |
| `PUT` | `/api/v1/users/me/onboarding-stage` | `USER200_5` | 가입 단계 선택 |
| `GET` | `/api/v1/onboarding` | `ONBOARDING200_1` | 첫 과외 준비 상태. 앱을 열 때 · 홈에 올 때 |
| `PATCH` | `/api/v1/onboarding` | `ONBOARDING200_2` | 준비 카드 숨기기 (4/4 후 ✕) |

세 API 모두 아래 같은 응답을 돌려준다.

## 가입 단계 선택

요청 `{ "stage": "PREPARING" }`. `PREPARING`은 첫 과외를 준비하고 있어요, `TEACHING`은 이미 과외를 하고 있어요다.

- [시작하기] 뒤에 PREPARING이면 소개서 입력(11.2.1)으로, TEACHING이면 과외 만들기(2.0.0)로 간다. 화면 이동은 프론트가 정한다.
- 다시 부르면 덮어쓴다. 프로필이 없으면 `USER404_2`, `stage`가 없으면 `COMMON400`이다.
- 고르기 전에는 `GET /users/me`의 `status`가 `STAGE_REQUIRED`다.
- 단계 선택이 생기기 전에 가입한 선생님은 V10에서 `TEACHING`으로 채웠다.

## 첫 과외 준비 상태

```json
{
  "stage": "PREPARING",
  "tabsLocked": true,
  "card": {
    "completedCount": 1, "canHide": false,
    "steps": [
      { "stepNo": 1, "done": true, "highlight": true, "subtitle": "진단 결과 보기 · 전문은 결제 후", "target": { "screen": "INTRO_PREVIEW" } },
      { "stepNo": 2, "done": false, "highlight": false, "subtitle": "학생 문의가 오면 · 이용권 1월 3일까지", "target": { "screen": "STUDENT_INFO" } },
      { "stepNo": 3, "done": false, "highlight": false, "subtitle": "교재, 수업 횟수, 기간별 진도", "target": { "screen": "STUDENT_INFO" } },
      { "stepNo": 4, "done": false, "highlight": false, "subtitle": "운영 방식 유형 확인, 학부모님 초대", "target": { "screen": "STUDENT_INFO" } }
    ]
  },
  "introCard": { "state": "DIAGNOSED", "filledCount": 5, "sectionCount": 8, "price": 12900 },
  "pass": { "passId": 21, "expiresAt": "2027-01-03T09:00:00" }
}
```

| 필드 | 설명 |
| --- | --- |
| `stage` | `PREPARING` · `TEACHING`. 아직 안 골랐으면 `null` |
| `tabsLocked` | `true`면 준비 중 홈(T-29), 일정 · 학생 · 리포트 · 수입 탭 잠금. 조건은 `PREPARING`이고 과외를 한 번도 만들지 않았을 때(`first_tutoring_created_at` 없음)다. 과외를 만든 뒤 모두 종료해도 다시 잠그지 않는다 |
| `card` | 첫 과외 준비 카드. `PREPARING`이고 숨기지 않았을 때만 있고, 그 외(`TEACHING` · 미선택 · 숨김)는 `null`이다. 과외를 먼저 만들어도('이미 학생이 있어요') 카드는 남은 단계를 그대로 보여 준다 |
| `card.completedCount` · `canHide` | n/4, 4/4일 때만 `canHide: true`(✕ · '첫 과외 준비를 모두 마쳤어요') |
| `card.steps[]` | `done`(✓), `highlight`(파란 테두리, 최대 하나. 전문이 열리기 전에는 ①, 열린 뒤에는 아직 안 한 첫 단계, 4/4면 없음), `subtitle`, `target.screen`(누르면 갈 화면) |
| `introCard` | 준비 중 홈의 '소개서 진단 결과를 저장해 뒀어요 / 8칸 중 n칸 완성 · 소개서 전문 받기 12,900원'. 진단했고 전문이 아직 안 열렸을 때만 있다. 4/4가 되거나 `card`를 숨기거나 과외를 만들어 `tabsLocked`가 `false`가 돼도 전문이 열릴 때까지 계속 준다. `PENDING`은 묶음 입금 확인 중('승인 대기' 배지)이다. `filledCount`는 입력으로 채운 칸(진단 배지 '작성됨') 수, `price`는 묶음 가격 설정값이다 |
| `pass` | 쓸 수 있는 커리큘럼 이용권 중 만료가 가장 가까운 것. 없으면 `null` |

**단계별 완료 · 문구 · 이동 화면**

| 단계 | 완료 | 설명 · 이동 |
| --- | --- | --- |
| ① 소개서 만들기 | 무료 진단을 마침 또는 소개서 전문 열림 (#209). 진단 없이 묶음 입금 확인만 기다리면 미완료 | 진단 전 '무료 진단과 미리보기부터' → `INTRO_INPUT`. 진단 후 · 입금 확인 중 '진단 결과 보기 · 전문은 결제 후' → `INTRO_PREVIEW`. 열림 '소개서 전문 열림 · 다시 보기, 복사' → `INTRO_FULL` |
| ② 학생 정보 넣기 | 학생 정보를 저장함 (지우지 않은 상담 학생 1명 이상, #213) | '학생을 찾으면 상담에서 들은 내용으로'. 이용권이 있으면 '학생 문의가 오면 · 이용권 M월 D일까지'. → `STUDENT_INFO` |
| ③ 커리큘럼 받기 | 커리큘럼을 한 번이라도 받음 (생성 성공, #213) | '교재, 수업 횟수, 기간별 진도' → 커리큘럼이 있으면 `CURRICULUM`(+ `target.curriculumId` = 가장 최근 커리큘럼), 없으면 `STUDENT_INFO`(+ `consultStudentId`) |
| ④ 과외 만들기 | 커리큘럼으로 만든 과외가 저장됨 (#151) | '운영 방식 유형 확인, 학부모님 초대' → 과외가 있으면 `STUDENT_TAB` / 넘기기를 눌렀지만 과외를 저장하지 않은 커리큘럼이 있으면 `TUTORING_FROM_CURRICULUM`(+ `curriculumId`, 그 커리큘럼으로 `POST /curricula/{id}/handoff`를 다시 불러 미리 채움) / 커리큘럼만 있으면 `CURRICULUM` / 없으면 `STUDENT_INFO` |

`target.screen` 값은 `INTRO_INPUT` · `INTRO_PREVIEW` · `INTRO_FULL` · `STUDENT_INFO` · `CURRICULUM` · `TUTORING_FROM_CURRICULUM` · `STUDENT_TAB`이다. `CURRICULUM`은 #149, `TUTORING_FROM_CURRICULUM`은 #151부터 쓴다.

②의 `target.consultStudentId`(#139)는 마지막으로 넣은 상담 학생(지운 것 제외)이다. 값이 있으면 T-26을 그 학생으로 다시 연다(`GET /api/v1/consult-students/{id}`, [consult.md](./consult.md)). 없으면 필드가 빠지고 빈 화면으로 연다. ②의 완료(✓)는 이용권이 없어 커리큘럼을 아직 못 받았어도 학생 정보를 저장하면 켜진다(#213). ③ · ④도 커리큘럼이 없으면 같은 상담 학생으로 T-26을 연다.

## 준비 카드 숨기기

요청 `{ "cardHidden": true }`. `true`만 받는다(다시 보이기는 없음). 숨기면 이후 `card`가 `null`이다.

| 상황 | HTTP | code |
| --- | --- | --- |
| `cardHidden`이 없거나 `false` | 400 | `COMMON400` |
| 프로필 없음 (조회 · 숨기기) | 404 | `ONBOARDING404_1` |
| 네 단계를 마치기 전 | 409 | `ONBOARDING409_1` |
