# API — 일정

> 공통 규칙 · 응답 형식 · 성공/에러 코드: [README](./README.md)

## 일정

일정 탭(5.1.1). 회차는 모두 공통 예정 회차 계산기(`LessonCalendar`)로 만든다 — 반복 일정을 펼치고 저장된 회차(기록 · 휴강 · 보강)로 덮어쓴다. 대상은 내 과외 중 삭제 안 됨. 종료(`ENDED`)한 과외는 **종료일까지의** 저장된 회차(기록 · 휴강)만 나온다. 기록하지 않은 회차와, 종료 전에 미리 잡아 둔 종료일 뒤 휴강은 나오지 않는다. 과외 수와 상관없이 쿼리 수가 일정하다(`ScheduleServiceIntegrationTest`). 선생님 일정은 과외와 함께 한 번에 읽는다.

### 한 달 달력 — `GET /api/v1/schedules/monthly?yearMonth=YYYY-MM` (`200`, `SCHEDULE200_1`)

```json
{
  "yearMonth": "2026-11",
  "today": "2026-11-11",
  "students": [ { "tutoringId": 31, "studentName": "김서아", "hasParentLink": true }, { "tutoringId": 35, "studentName": "이도윤", "hasParentLink": false } ],
  "days": [
    { "date": "2026-11-11", "lessons": [ { "tutoringId": 31, "canceled": true, "makeup": false }, { "tutoringId": 35, "canceled": false, "makeup": false } ], "lessonCount": 2, "eventCategories": ["EXAM"] }
  ]
}
```

- `students`: 범례, 수업 중 과외만 tutoringId 오름차순(프론트가 이 순서로 색을 정함). 일정 추가 시트의 학생 칩도 이 목록을 쓴다. `hasParentLink`는 초대를 수락한(`AGREED`) 학부모가 있는지이고, '학부모님 링크에도 보이기' 스위치를 켤 수 있는지 판단한다. 종료한 과외는 `days`에 지난 기록이 나와도 범례에는 없다.
- `days`: 수업이나 선생님 일정이 있는 날만 날짜순, `lessons`는 시작 시각순. 일정만 있는 날은 `lessons: []`, `lessonCount: 0`.
- `eventCategories`: 그날 선생님 일정 종류(`EXAM` · `TEXTBOOK_FEE` · `BIRTHDAY` · `CONSULT` · `ETC`). 등록순으로 중복 없이 최대 2개이고, 달력 칸의 네모로 그린다.

### 그날 일정 · 수업 — `GET /api/v1/schedules/daily?date=YYYY-MM-DD&tutoringId=` (`200`, `SCHEDULE200_2`)

`date` 없으면 오늘, `tutoringId` 있으면 그 과외만(종료한 과외도 지난 기록을 볼 수 있다).

일정 탭(T-11) 날짜 목록과 **홈 화면 오늘 수업(T-09)이 함께 쓰는 API**다. 홈은 `date` 없이 불러 `sessions`만 쓴다 (`events` · `upcoming`은 쓰지 않음). 홈 카드에 필요한 학생 이름 · 학년 · 과목 · 정규 일정 · 진행 회차는 `studentName` · `gradeLevel` · `subjectName` · `regularSchedules` · `cycle`에 있다.

```json
{
  "date": "2026-11-11",
  "isToday": true,
  "events": [ { "eventId": 70, "category": "TEXTBOOK_FEE", "categoryOther": null, "categoryName": "교재비", "tutoringId": 31, "studentName": "김서아", "date": "2026-11-11", "memo": "교재 2권", "shareWithParent": false } ],
  "sessions": [
    {
      "sessionId": null, "scheduleId": 9, "originalDate": "2026-11-11",
      "date": "2026-11-11", "startTime": "20:30", "endTime": "22:00",
      "tutoringId": 35, "studentName": "이도윤", "subjectName": "영어 · 수학",
      "sessionType": "REGULAR", "status": "SCHEDULED", "cancelReason": null,
      "hasRecord": false, "timeChanged": false, "pendingTimeChange": false, "makeup": null,
      "gradeLevel": 8, "gradeLabel": "중2",
      "regularSchedules": [
        { "dayOfWeek": 3, "startTime": "20:30", "endTime": "22:00" },
        { "dayOfWeek": 6, "startTime": "14:00", "endTime": "15:30" }
      ],
      "cycle": { "cycleNo": 1, "noInCycle": 3, "recognizedCount": 2, "settlementSessionCount": 4, "startsNewCycle": false, "isPredicted": true },
      "action": "RECORD"
    }
  ],
  "upcoming": []
}
```

- `sessions`: 그날 수업, 시작 시각순. 저장 전 회차는 `sessionId: null`이고 (`scheduleId`, `originalDate`)로 기록 · 휴강 API에 보낸다.
- `upcoming`: 오늘일 때만 **내일부터** 수업 최대 3건(8주 안, 휴강 포함). 오늘 수업은 시작 전이어도 `sessions`에만 나온다. 오늘이 아니면 `[]`.
- `subjectName`: 과목 순서대로 ` · `로 이음, 기타는 직접 입력한 과목명.
- `gradeLevel` · `gradeLabel`: **카드 날짜 기준** 현재 학년과 그 라벨. `gradeLevel`은 1~12 = 초1~고3, 0 = 기타, 학년도는 3월에 시작해 3월마다 하나씩 오르고 고3을 넘으면 13 이상(졸업)이다. `gradeLabel`은 `초1`~`초6` · `중1`~`중3` · `고1`~`고3`, 13 이상은 `졸업`, 기타는 직접 입력값. 학생 목록(`GET /api/v1/tutorings`)의 `gradeLevel` · `gradeLabel`과 같은 규칙이다.
- `regularSchedules`: 그 과외의 정규 일정 중 **카드 날짜에 적용 중인 것**만, 요일(`dayOfWeek` 1=월~7=일) → 시작 시각순. 다가오는 수업 카드는 그 카드 날짜 기준이라, 요일을 바꾼 뒤의 카드는 바뀐 일정을 받는다.
- `cycle`: 기록한 인정 회차는 확정 번호, 지난 미기록은 '지금 기록하면 될 번호'(인정 수 + 1), 앞으로의 예정은 남은 회차를 넘으면 다음 사이클(`startsNewCycle`), 미인정 휴강은 `noInCycle: null`.
- `action`: 기록됨 · 휴강 · 보강 = `NONE`, 오늘 · 지난 미기록 정규 = `RECORD`, 앞으로의 정규 예정 = `ADJUST`. 정산이 끝난 날짜의 미기록 회차는 만들지 않는다.
- `events`: 그날 선생님 일정(등록순). 카드는 `categoryName` + `studentName`, 시각 '종일', 아래 `memo`다. `tutoringId`로 거르면 그 과외의 일정만 준다('학생 없이' 일정은 빠짐).
- `timeChanged`: 시간을 바꾼 회차('· 시간 변경'). `pendingTimeChange`: 시간 바꾸기를 요청했지만 아직 반영 전(카톡을 안 보냈거나 보냈어요를 안 부름). [수업 시간 바꾸기](./record.md#수업-시간-바꾸기-524)
- `cancelReason`: 저장된 휴강(`CANCELED`) 회차의 사유 `STUDENT_SAME_DAY` · `STUDENT_ADVANCE` · `TEACHER` · `HOLIDAY` ([휴강](./record.md#휴강)과 같은 값). 휴강이 아니면 `null`.
- `makeup`: 그 휴강 회차에 걸린 보강 요청(휴강 1건당 최대 1건). 휴강이 아니거나 요청이 없으면 `null` → 카드는 '휴강'만.

  ```json
  "makeup": { "makeupRequestId": 501, "status": "SELECTED", "selectedDate": "2026-12-18", "selectedStartTime": "20:00", "isExpired": false, "isCandidatesShared": true }
  ```

  | 값 | 카드 (T-11 '휴강 · 보강 …') |
  | --- | --- |
  | `SELECTED` | 학부모가 고른 날짜 · 시각 `selectedDate` · `selectedStartTime` |
  | `SENT`, `isExpired: false` | 선택 대기 |
  | `SENT`, `isExpired: true` | 후보 시작 시각이 모두 지남 (학부모 화면 '후보날짜 만료') |
  | `OTHER_DATE_REQUESTED` | 학부모가 다른 날짜를 요청함 |

  - `isCandidatesShared`: 지금 후보를 보강 카톡으로 보냈는지. 후보를 저장하고 공유 창을 닫았으면 `false`라 '학부모 선택 대기' 대신 [카톡 보내기]를 띄운다.
  - `SELECTED`가 아니면 `selectedDate` · `selectedStartTime`은 `null`. `isExpired`는 `SENT`일 때만 true가 될 수 있다(서버 시각 기준).
  - 학생 상세 `upcoming.makeup`([tutoring.md](./tutoring.md))과 같은 모양 + `isExpired`다. 상세는 **진행 중인 요청 하나**만 보여 줘서 만료된 `SENT` · 지난 `SELECTED`를 빼지만, 이 카드는 **그 휴강 회차의 요청**이라 지난 보강 · 만료된 요청도 그대로 준다. 만료 · 확정 판단은 두 API가 같은 규칙(`MakeupRequest`)을 쓴다.
  - 휴강 카드 수와 상관없이 회차 · 보강 요청을 한 번씩(회차 id IN) 읽고, 휴강 카드가 없으면 읽지 않는다.
- `monthly`의 `lessons[]`는 점 색만 그려서 `canceled` · `makeup` 불리언 그대로다 (사유 · 보강 상태 없음).

| 상황 | HTTP | code |
| --- | --- | --- |
| `yearMonth` · `date` · `tutoringId` 형식 오류 (`result`에 파라미터 메시지) / `yearMonth` 누락 (`result: null`) | 400 | `COMMON400` |
| `tutoringId`가 내 수업 중 과외가 아님 (Notion `TUTORING404_1`) | 404 | `SCHEDULE404_1` |


## 선생님 일정 (5.1.3)

일정 탭 [＋] 시트로 수업 외에 챙길 날을 넣는다. 제목은 없고 종류('기타'는 직접 입력) · 날짜 · 학생 · 메모 · 공유 여부만 있다. **회차 · 정산에는 영향이 없다.**

| 메서드 | 경로 | 코드 | 설명 |
| --- | --- | --- | --- |
| `POST` | `/api/v1/events` | `SCHEDULE201_1` (201) | 일정 추가 |
| `PUT` | `/api/v1/events/{eventId}` | `SCHEDULE200_3` | 일정 수정 (모든 값을 다시 보냄) |
| `DELETE` | `/api/v1/events/{eventId}` | `SCHEDULE200_4` | 일정 삭제 (`result: null`) |

```json
{ "category": "EXAM", "tutoringId": 31, "date": "2026-12-18", "memo": "2학기 기말고사 · 수학", "shareWithParent": true }
```

| 필드 | 필수 | 설명 |
| --- | --- | --- |
| `category` | O | `EXAM` 학교 시험 · `TEXTBOOK_FEE` 교재비 · `BIRTHDAY` 생일 · `CONSULT` 상담 · `ETC` 기타. **화면 이름이 아니라 코드로 보낸다** |
| `categoryOther` | X | `ETC`를 골랐을 때 직접 입력한 내용 20자 (#236). 메모와 따로 저장한다. 공백만이면 쓰지 않은 것으로 보고, 다른 종류면 저장하지 않는다(수정으로 종류를 바꾸면 지워진다). 학부모 링크 · 캘린더 피드에는 보내지 않는다 |
| `tutoringId` | X | 내 수업 중 과외. `null`이면 '학생 없이' |
| `date` | O | 날짜 (하루) |
| `memo` | X | 40자. 공백만이면 쓰지 않은 것으로 본다. 학부모 링크 · 캘린더 피드에는 보내지 않는다 |
| `shareWithParent` | O | '학부모님 링크에도 보이기'. 학생을 골랐고 그 학생에게 초대를 수락한 학부모가 있을 때만 `true`. 기본값(시험 · 상담만 켬)은 프론트가 정한다 |

- 응답은 daily `events[]`의 항목과 같은 모양이다. `categoryName`은 화면에 그대로 쓰는 이름이라, '기타'에 직접 입력한 내용이 있으면 그 내용이고 없으면 '기타'다. 수정 시트를 채울 때는 `category`와 `categoryOther`를 쓴다.
- 공유가 켜지면(새로 켰거나, 공유 중에 학생을 바꿨을 때) 초대를 수락한 학부모마다 발송 기록 '일정 공유'가 남는다. 수락 전 학부모에게는 남기지 않는다(`link_shares`: kind `EVENT_SHARE`, 채널 `LINK_PAGE`, 상태 `SENT`, `sent_via` `SYSTEM`).
- 공유를 켠 일정은 학부모 링크 '다가오는 일정'(`GET /api/v1/links/{token}`의 `upcoming[]`, `SHARED_EVENT`)과 학부모 캘린더 피드에 종류 · 날짜만 나온다 (#137, [link.md](./link.md)).

| 상황 | HTTP | code |
| --- | --- | --- |
| 필수 누락 · 메모 40자 초과 · '기타' 내용 20자 초과 · '학생 없이'인데 공유 켬(`result.shareTargetValid`) | 400 | `COMMON400` |
| 학생이 내 수업 중 과외가 아님 | 404 | `SCHEDULE404_1` |
| 내 일정이 아님 · 지운 일정 | 404 | `SCHEDULE404_2` |
| 프로필 없음 | 404 | `SCHEDULE404_3` |
| 초대를 수락한 학부모가 없는 학생인데 공유 켬 | 409 | `SCHEDULE409_1` |

## 캘린더 구독 (5.1.2)

일정 탭 범례 옆 [＋ 내 캘린더에 추가] → T-36 시트. 구글 · 애플 캘린더가 수담 일정을 구독해서 휴강 · 보강 · 일정 추가가 자동으로 따라간다(앱마다 반영이 몇 시간 늦을 수 있음).

| 메서드 | 경로 | 코드 | 설명 |
| --- | --- | --- | --- |
| `POST` | `/api/v1/calendar-subscriptions/me` | `SCHEDULE200_5` | 구독 주소. 살아 있는 주소가 있으면 그대로, 없으면 새로 발급 |
| `POST` | `/api/v1/calendar-subscriptions/me/reissue` | `SCHEDULE200_6` | 재발급. 이전 주소는 바로 404 |
| `GET` | `/cal/{token}.ics` | `text/calendar` | ICS 피드. **로그인 없이** 토큰으로 연다 (`SecurityConfig`의 `/cal/**`) |

```json
{
  "feedUrl": "https://api.sudam.app/cal/{token}.ics",
  "webcalUrl": "webcal://api.sudam.app/cal/{token}.ics",
  "googleUrl": "https://calendar.google.com/calendar/r?cid=webcal%3A%2F%2Fapi.sudam.app%2Fcal%2F{token}.ics",
  "issuedAt": "2026-12-14T15:00:00"
}
```

- [구글 캘린더]는 `googleUrl`을, [애플 캘린더]는 `webcalUrl`을 연다.
- 주소 앞부분은 백엔드 주소(`app.calendar.feed-base-url`, dev는 `APP_BASE_URL`)다. 캘린더 앱이 직접 가져가기 때문이다.
- 선생님마다 살아 있는 주소는 1개다(`calendar_subscriptions.active_key` 유일). 탈퇴하면 모두 폐기한다.
- 아래는 선생님 피드 내용이다. 학부모 피드(`PARTICIPANT`)는 [link.md 학부모 캘린더 구독 주소](./link.md)를 본다.
- 피드는 오늘 기준 과거 4주부터 미래 8주까지 넣는다.
  - 수업 중 과외의 수업이 들어가고, 종료한 과외는 뺀다. 제목은 `서아 영어 수업`(이름이 3자 이상이면 성을 뺀다)이다. 휴강은 `[휴강] …`, 보강은 `[보강] …`이다.
  - 선생님 일정은 종일 일정이고, 제목은 종류(학생이 있으면 ` · 서아`)다.
  - **금액 · 메모는 넣지 않는다.**
- 정규 회차의 UID는 (반복 일정, 원래 날짜)로 정해서 기록 전후에 바뀌지 않는다. 그래서 캘린더 앱에서 일정이 겹치지 않는다.
- 없거나 폐기된 토큰은 404 `SCHEDULE404_4`(JSON)다. 가져갈 때마다 `last_fetched_at`을 남긴다.
- 학부모 링크의 캘린더 구독(9.2.3, `PARTICIPANT`)은 `POST /api/v1/links/{token}/calendar-subscription`(#137)이다. 같은 `/cal/{token}.ics`로 가져간다.
---
