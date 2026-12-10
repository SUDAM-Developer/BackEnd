# API — 일정

> 공통 규칙 · 응답 형식 · 성공/에러 코드: [README](./README.md)

## 일정

일정 탭(5.1.1). 회차는 모두 공통 예정 회차 계산기(`LessonCalendar`)로 만든다 — 반복 일정을 펼치고 저장된 회차(기록 · 휴강 · 보강)로 덮어쓴다. 대상은 내 과외 중 수업 중(`ACTIVE`) · 삭제 안 됨. 과외 수와 상관없이 쿼리 수가 일정하다(monthly 4 · daily 10, `ScheduleServiceIntegrationTest`).

### 한 달 달력 — `GET /api/v1/schedules/monthly?yearMonth=YYYY-MM` (`200`, `SCHEDULE200_1`)

```json
{
  "yearMonth": "2026-11",
  "today": "2026-11-11",
  "students": [ { "tutoringId": 31, "studentName": "김서아" }, { "tutoringId": 35, "studentName": "이도윤" } ],
  "days": [
    { "date": "2026-11-11", "lessons": [ { "tutoringId": 31, "canceled": true, "makeup": false }, { "tutoringId": 35, "canceled": false, "makeup": false } ], "lessonCount": 2, "eventCategories": [] }
  ]
}
```

- `students`: 범례, tutoringId 오름차순(프론트가 이 순서로 색을 정함). `days`: 수업이 있는 날만 날짜순, `lessons`는 시작 시각순.
- `eventCategories`: 선생님 일정(`teacher_events`, PR-9) 전까지 항상 `[]`.

### 그날 일정 · 수업 — `GET /api/v1/schedules/daily?date=YYYY-MM-DD&tutoringId=` (`200`, `SCHEDULE200_2`)

`date` 없으면 오늘, `tutoringId` 있으면 그 과외만.

일정 탭(T-11) 날짜 목록과 **홈 화면 오늘 수업(T-09)이 함께 쓰는 API**다. 홈은 `date` 없이 불러 `sessions`만 쓴다 (`events` · `upcoming`은 쓰지 않음). 홈 카드에 필요한 학생 이름 · 학년 · 과목 · 정규 일정 · 진행 회차는 `studentName` · `gradeLevel` · `subjectName` · `regularSchedules` · `cycle`에 있다.

```json
{
  "date": "2026-11-11",
  "isToday": true,
  "events": [],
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
- `upcoming`: 오늘일 때만 지금 시각 이후 수업 최대 3건(8주 안, 휴강 포함). 오늘이 아니면 `[]`.
- `subjectName`: 과목 순서대로 ` · `로 이음, 기타는 직접 입력한 과목명.
- `gradeLevel` · `gradeLabel`: **카드 날짜 기준** 현재 학년과 그 라벨. `gradeLevel`은 1~12 = 초1~고3, 0 = 기타, 학년도는 3월에 시작해 3월마다 하나씩 오르고 고3을 넘으면 13 이상(졸업)이다. `gradeLabel`은 `초1`~`초6` · `중1`~`중3` · `고1`~`고3`, 13 이상은 `졸업`, 기타는 직접 입력값. 학생 목록(`GET /api/v1/tutorings`)의 `gradeLevel` · `gradeLabel`과 같은 규칙이다.
- `regularSchedules`: 그 과외의 정규 일정 중 **카드 날짜에 적용 중인 것**만, 요일(`dayOfWeek` 1=월~7=일) → 시작 시각순. 다가오는 수업 카드는 그 카드 날짜 기준이라, 요일을 바꾼 뒤의 카드는 바뀐 일정을 받는다.
- `cycle`: 기록한 인정 회차는 확정 번호, 지난 미기록은 '지금 기록하면 될 번호'(인정 수 + 1), 앞으로의 예정은 남은 회차를 넘으면 다음 사이클(`startsNewCycle`), 미인정 휴강은 `noInCycle: null`.
- `action`: 기록됨 · 휴강 · 보강 = `NONE`, 오늘 · 지난 미기록 정규 = `RECORD`, 앞으로의 정규 예정 = `ADJUST`. 정산이 끝난 날짜의 미기록 회차는 만들지 않는다.
- 아직 고정값: `events` = `[]`(PR-9), `cancelReason` = `null`(휴강 사유 컬럼 전), `pendingTimeChange` = `false`(시간 변경 전), `makeup` = `null`(보강 전), `timeChanged` = `false`(시간 변경 컬럼 전).

| 상황 | HTTP | code |
| --- | --- | --- |
| `yearMonth` · `date` · `tutoringId` 형식 오류 (`result`에 파라미터 메시지) / `yearMonth` 누락 (`result: null`) | 400 | `COMMON400` |
| `tutoringId`가 내 수업 중 과외가 아님 (Notion `TUTORING404_1`) | 404 | `SCHEDULE404_1` |

---
