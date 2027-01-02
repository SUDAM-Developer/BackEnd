# API — 수업 기록

> 공통 규칙 · 응답 형식 · 성공/에러 코드: [README](./README.md)

## 수업 기록

### 회차 기록 화면 조회 — `GET /api/v1/tutorings/{tutoringId}/record-form?sessionId=` 또는 `?scheduleId=&originalDate=` 또는 `?date=` (`200`, `RECORD200_1`)

기록할 회차의 기록 화면(T-10) 정보. 일정 탭(`daily`) 카드에 `sessionId`가 있으면 `sessionId`로, 없으면 (`scheduleId`, `originalDate`)로 연다. 같은 값으로 아래 `POST records`에 저장한다. 일정 탭의 '기록됨' 회차를 `sessionId`로 열면 **수정 모드**다: `record`에 저장된 값이 담기고, 고친 값은 아래 `PUT /sessions/{sessionId}/record`로 보낸다.

수업을 종료한 과외는 기록한 회차만 `sessionId`로 **보기**로 열린다 (3차 QA, #246). 진행 중 사이클이 없어도 열고, `sameDayCancelRecognized`는 `false`다. 수정은 막히므로(`TUTORING409_2`) 프론트는 [기록 보기]로 띄운다. 기록하지 않은 회차 · (`scheduleId`, `originalDate`)로 열면 지금처럼 `RECORD404_4` / `RECORD400_1`이다.

| 파라미터 | 필수 | 제약 |
| --- | --- | --- |
| `sessionId` | 조건부 | 저장된 예정(`SCHEDULED`) 회차 — 보강 · 시간을 바꾼 정규 회차, 또는 기록한(`COMPLETED`) 회차(수정 모드). 이 과외의 회차 |
| `scheduleId` · `originalDate` | 조건부 | 저장 전 정규 회차. 이 과외의 반복 일정 / `yyyy-MM-dd`, 일정 요일 · 적용 기간 · 과외 기간 안. 미래 날짜도 열 수 있다 (저장 시 `RECORD400_2`) |
| `date` | 조건부 | 선생님이 T-10 날짜 탭에서 고른 기록 날짜 (`yyyy-MM-dd`, #170). 아래 '날짜로 열기' |

`sessionId` · (`scheduleId`, `originalDate`) · `date` 중 하나만 보낸다.

```json
{
  "sessionId": null, "scheduleId": 31, "originalDate": "2026-09-30",
  "sessionDate": "2026-09-30", "startTime": "18:00", "endTime": "19:30",
  "sessionType": "REGULAR", "studentName": "윤서아", "sameDayCancelRecognized": false, "noInCycle": 8,
  "cycle": { "cycleNo": 1, "recognizedCount": 7, "settlementSessionCount": 8 },
  "textbooks": [
    { "textbookId": 11, "name": "수능특강 영어", "progressUnit": "CUSTOM", "customUnitLabel": "강", "lastPosition": 6 },
    { "textbookId": 12, "name": "Grammar Zone 기본", "progressUnit": "UNIT", "customUnitLabel": null, "lastPosition": 17 }
  ],
  "previousHomework": "6강 예습",
  "record": null
}
```

기록한 회차(수정 모드)는 `record`가 채워진다:

```json
"record": {
  "understanding": "MEDIUM", "previousHomeworkResult": "PARTIAL",
  "nextHomework": "8강 풀기", "observationMemo": "집중이 좋았음",
  "progress": [ { "textbookId": 11, "startPosition": 6, "endPosition": 7 } ]
}
```

보강 회차(`sessionId`로 연 경우)는 `"sessionId": 1201, "scheduleId": null, "originalDate": null, "sessionType": "MAKEUP"`이고 날짜 · 시각은 그 행의 값이다. 시간을 바꾼 정규 회차는 세 값이 모두 있고 시각은 바뀐 시각이다.

- `noInCycle` · `cycle`: 일정 탭(`daily`) 카드와 같은 계산(정규 · 보강 공통). 지난 미기록은 '지금 기록하면 될 번호'(진행 중 인정 수 + 1), 오늘 이후는 그 날짜까지의 예정 회차로 예측한 번호(다음 사이클일 수 있다). `recognizedCount`는 이번 회차 제외.
- `textbooks[]`: 과외 교재 ID 순. `lastPosition` = 이 회차 날짜보다 **앞선** 기록의 마지막 끝 진도, 앞선 기록이 없으면 교재 시작 진도(`start_position`, 기본 0).
- `previousHomework`: 이 회차 날짜보다 앞선 직전 기록의 `nextHomework`. 직전 기록에 숙제가 없으면 더 이전으로 거슬러 가지 않고 `null`.
- '앞선' 기준이라 지난 수업을 늦게 기록해도 그 시점의 진도 · 숙제가 나온다.
- `sessionId`: 저장된 예정 회차면 값, 저장 전 정규 회차면 `null`. 값이 있으면 저장 API에도 `sessionId`로 보낸다.
- `record`: 기록한 회차(수정 모드)면 저장된 기록 · 진도, 기록 전 회차면 `null`. `progress`는 교재 ID 순이고 [안 함] 교재는 없다. 수정 모드여도 `textbooks[].lastPosition` · `previousHomework`는 이 회차보다 앞선 기록 기준이다.
- `sameDayCancelRecognized`: 진행 중 사이클에 적용되는 정책의 학생 당일 취소 인정 여부. 휴강 시트 안내 문구("{학생} 학생의 정책은 {인정/미인정}")용이고, 실제 인정 여부는 휴강 저장 응답의 `isRecognized`를 쓴다.
- 정산된 날짜(마지막 정산 사이클의 마지막 인정 날짜 이하)는 열 수 없다. 정규 · 저장 회차 공통이며 휴강과 같은 기준이다. 단, `sessionId`로 연 기록한 회차(수정 모드)는 정산된 날짜여도 열린다.
- `sameDayRecordSessionId` · `nearbyLesson`: 회차 참조로 열면 항상 `null`이다 (날짜로 열 때만 채운다).

**날짜로 열기** (`?date=`, #170): 피그마 T-10 ① '날짜 탭으로 지난 날짜 선택'. **추가 회차** 기준 화면에, 저장 전에 띄울 질문 두 가지의 재료를 함께 준다.

```json
{
  "sessionId": null, "scheduleId": null, "originalDate": null,
  "sessionDate": "2026-10-02", "startTime": null, "endTime": null,
  "sessionType": "EXTRA", "studentName": "윤서아", "sameDayCancelRecognized": false, "noInCycle": 8,
  "cycle": { "cycleNo": 1, "recognizedCount": 7, "settlementSessionCount": 8 },
  "textbooks": [ ... ], "previousHomework": "6강 예습", "record": null,
  "sameDayRecordSessionId": null,
  "nearbyLesson": { "sessionId": null, "scheduleId": 31, "originalDate": "2026-09-30", "date": "2026-09-30" }
}
```

- `noInCycle` · `cycle`: 추가 회차는 일정에 없어 '지금 기록하면 될 번호'(진행 중 인정 수 + 1)다.
- `textbooks[]` · `previousHomework`: `date`보다 앞선 기록 기준 (회차로 열 때와 같은 규칙).
- `sameDayRecordSessionId`: 그날 이미 기록한(`COMPLETED`) 회차. 있으면 저장 전에 피그마 ⑧ **[덮어쓰기]** / **[추가 회차로 저장]**을 묻는다. [덮어쓰기]는 이 ID로 `PUT /sessions/{sessionId}/record`(회차 증가 없음), [추가 회차로 저장]은 `POST records`에 `recordDate`만 보낸다.
- `nearbyLesson`: `date` ±3일 안에서 가장 가까운 **미기록 정규 예정 회차**(보강 제외, 거리가 같으면 앞 날짜). `nearbyLesson.date`가 고른 `date`와 같으면 그 회차를 그대로 기록하면 되고(질문 없음), 다르면 "O월 O일 수업으로 기록할까요?" **[그 수업으로]**(이 회차 참조 + `recordDate`) / **[추가 회차로]**(`recordDate`만)를 묻는다. 없으면 `null`이고 추가 회차로 저장한다.
- 미래 날짜도 열린다 (저장 시 `RECORD400_2`). 정산된 날짜는 `RECORD409_4`, 과외를 만든 날보다 앞이면 `RECORD400_5`.

| 상황 | HTTP | code |
| --- | --- | --- |
| 회차 지정 방식 조합 오류 — 여러 방식을 함께 보냄 · 아무것도 없음 · 한쪽만 (`result.lessonRef`) / 날짜 형식 · 타입 오류 (`result`에 파라미터명) | 400 | `COMMON400` |
| 일정 요일 · 적용 기간 · 과외 기간 밖 | 400 | `RECORD400_1` |
| 과외(없음 · 삭제 · 남의 과외) / 일정 없음 / 회차 없음 · 다른 과외의 회차 | 404 | `RECORD404_1` / `_2` / `_4` |
| 이미 기록한 회차를 (`scheduleId`, `originalDate`)로 엶 (`sessionId`로 열면 수정 모드) / 진행 중 사이클 없음 (종료 과외의 기록 보기는 제외) / 휴강한 회차 / 정산된 날짜 | 409 | `RECORD409_1` / `_2` / `_3` / `_4` |
| (`scheduleId`, `originalDate`)로 왔는데 그 날짜에 저장된 예정 회차(시간 변경)가 있음 → `sessionId`로 다시 요청 | 409 | `RECORD409_5` |

### 수업 기록 저장 — `POST /api/v1/tutorings/{tutoringId}/records` (`201`, `RECORD201_1`)

수업 한 회차를 기록한다(`sessions` · `session_records` · `session_progress`). 저장 전 정규 회차는 `sessions` 행을 새로 만들고, 저장된 예정 회차(보강 · 시간 변경)는 **새 행 없이 그 행을** `COMPLETED` · 인정 회차 · 진행 중 사이클로 바꾼다(날짜 · 시각 · `time_changed_at`은 그대로). 인정 회차가 정산 회차에 닿으면 **같은 트랜잭션에서 정산**한다: 사이클 SETTLED · 다음 사이클 열기 → 정산 리포트 → 교육비 청구. 실패하면 전부 롤백. `recordDate`로 추가 회차 · 날짜를 옮긴 기록도 저장한다 (#170, 아래 표).

| 요청 필드 | 필수 | 제약 |
| --- | --- | --- |
| `sessionId` | 조건부 | 저장된 예정(`SCHEDULED`) 회차 — 보강 · 시간을 바꾼 정규 회차. 실제 수업 날짜가 오늘 이전(포함) |
| `scheduleId` · `originalDate` | 조건부 | 저장 전 정규 회차. 이 과외의 반복 일정 / `yyyy-MM-dd`, 일정 요일 · 적용 기간 · 과외 기간 안, 오늘 이전(포함) |
| `recordDate` | X | 실제 수업한 날짜 `yyyy-MM-dd`, 오늘 이전(포함). 보내면 미래 날짜 검사는 이 날짜 기준 |
| `progress[]` | X | 0~5개, `textbookId` 중복 불가. [안 함] 교재는 제외. 모두 [안 함]이면 빈 배열(또는 생략)로 보내고 진도 없이 저장한다 |
| `progress[].textbookId` / `startPosition` / `endPosition` | O | 이 과외의 교재 / 0 이상 / `startPosition` 이상 |
| `understanding` | O | `HIGH` / `MEDIUM` / `LOW` |
| `previousHomeworkResult` | X | `DONE` / `PARTIAL` / `NOT_DONE`. 지난 숙제 없으면 `null` |
| `nextHomework`, `observationMemo` | X | 100자 이내 |

`sessionId` 또는 (`scheduleId`, `originalDate`) 중 하나만 보낸다. 기록 화면 응답에 `sessionId`가 있으면 `sessionId`로 보낸다. `recordDate`와의 조합은 아래와 같다.

| 보내는 값 | 동작 | sessions 행 |
| --- | --- | --- |
| 회차 참조만 | 예정 회차를 그 날짜로 기록 (지금까지와 같음) | |
| 회차 참조 + `recordDate` | **[그 수업으로]**: 그 정규 회차를 `recordDate`에 한 것으로 기록. `recordDate`가 예정일과 같으면 회차 참조만 보낸 것과 같다 | 저장 전 회차는 `original_date` = 예정일, `session_date` = `recordDate`로 새 행. 시간을 바꾼 회차(저장 행)는 그 행의 `session_date`만 바뀐다(시각 그대로). 일정 탭에서는 원래 날짜의 예정 회차가 사라지고 기록 날짜에 나온다 |
| `recordDate`만 | **[추가 회차로]**: 일정에 없는 수업을 인정 회차로 진행 중 사이클에 넣는다. 정산 회차에 닿으면 기존처럼 정산 | `session_type = EXTRA`, `schedule_id` · `original_date` · 시각 NULL |

- [그 수업으로]는 **정규 회차만**, 예정일 **±3일 안**으로만 옮긴다(`RECORD400_4`). 보강은 원래 날짜가 없어 옮기지 않는다. 예정일이 오늘 이후여도(당겨서 수업) `recordDate`가 오늘 이전이면 된다.
- 기록 날짜(`recordDate`)도 정산된 날짜면 `RECORD409_4`.
- [추가 회차로]는 과외를 만든 날보다 앞이면 `RECORD400_5`, 그날 이미 기록한 회차가 있으면 `RECORD409_7`(덮어쓰기는 기록 수정 API로). 저장은 과외 행을 잠근 뒤 해서 두 번 눌러도 추가 회차는 하나다.
- 기록 날짜에 그 과외의 다른 예정 수업이 있는지는 검사하지 않는다. 질문은 기록 화면 '날짜로 열기'의 `nearbyLesson`으로 프론트가 띄운다.

[그 수업으로]: `{ "scheduleId": 31, "originalDate": "2026-09-30", "recordDate": "2026-10-02", "progress": [ ... ], ... }`
추가 회차: `{ "recordDate": "2026-10-02", "progress": [ ... ], "understanding": "HIGH", ... }`

```json
{
  "scheduleId": 31, "originalDate": "2026-09-30",
  "progress": [ { "textbookId": 11, "startPosition": 7, "endPosition": 7 } ],
  "understanding": "HIGH", "previousHomeworkResult": "DONE", "nextHomework": "7강 예습", "observationMemo": null
}
```

보강 회차: `{ "sessionId": 1201, "progress": [ ... ], "understanding": "HIGH", ... }`

응답:

```json
{
  "sessionId": 1199,
  "noInCycle": 8,
  "cycle": { "cycleNo": 1, "recognizedCount": 8, "settlementSessionCount": 8 },
  "settlement": { "settled": true, "cycleId": 88, "reportId": 21, "invoiceId": 301 }
}
```

- `sessionId`: 저장 전 정규 회차 · 추가 회차면 새로 만든 행, 저장된 예정 회차면 요청한 그 행의 ID.
- `noInCycle`: 사이클 안 인정 회차 순번(1부터). 늦게 기록한 지난 수업이면 마지막 번호가 아닐 수 있다.
- `cycle`: 기록이 들어간 사이클 현황. 정산했으면 방금 닫은 사이클 기준.
- `settlement`: 정산하지 않았으면 `settled: false`, ID는 모두 `null`.

| 상황 | HTTP | code |
| --- | --- | --- |
| 필드 검증 실패 · 회차 지정 방식 조합 오류 (`result`에 필드별 메시지, 조합 오류는 `result.lessonRef`) / 날짜 형식 · enum 오류 (`result: null`) | 400 | `COMMON400` |
| 일정 요일 · 기간 밖 / 미래 날짜 (보강도 실제 수업 날짜, `recordDate`가 있으면 그 날짜 기준) / 시작 > 끝 진도 | 400 | `RECORD400_1` / `_2` / `_3` |
| [그 수업으로]인데 예정일과 3일 넘게 차이 남 · 보강 회차 | 400 | `RECORD400_4` |
| [추가 회차로] 날짜가 과외를 만든 날보다 앞 | 400 | `RECORD400_5` |
| 과외(없음 · 삭제 · 남의 과외) / 일정 / 교재 / 회차 없음 · 다른 과외의 회차 | 404 | `RECORD404_1` / `_2` / `_3` / `_4` |
| 이미 기록 / 진행 중 사이클 없음 / 휴강한 회차 / 정산된 날짜 | 409 | `RECORD409_1` / `_2` / `_3` / `_4` |
| (`scheduleId`, `originalDate`)로 왔는데 저장된 예정 회차(시간 변경)가 있음 → `sessionId`로 다시 요청 | 409 | `RECORD409_5` |
| [추가 회차로] 그날 이미 기록한 회차가 있음 | 409 | `RECORD409_7` |
| 정산할 정책 없음 (데이터 이상) | 500 | `SETTLEMENT500_1` |

저장은 과외 행을 잠근 뒤(`SELECT … FOR UPDATE`, 정산과 같은 잠금) 해서 요청이 한 줄로 선다. 같은 회차를 두 번 저장하면 늦은 요청은 `RECORD409_1`, 같은 날 추가 회차는 `RECORD409_7`.

### 수업 기록 수정 — `PUT /api/v1/sessions/{sessionId}/record` (`200`, `RECORD200_2`)

기록한 회차의 기록 · 진도를 **통째로** 바꾼다. 기록 화면(수정 모드)에서 고친 값을 보낸다. 회차 날짜 · 인정 여부 · 사이클은 바꾸지 않는다.

| 요청 필드 | 필수 | 제약 |
| --- | --- | --- |
| `sessionId` (path) | O | 기록한 회차. 이 선생님 과외의 회차 |
| `progress[]` · `understanding` · `previousHomeworkResult` · `nextHomework` · `observationMemo` | | 저장(`POST records`)과 같음 (회차 지정 필드 없음) |

```json
{
  "progress": [ { "textbookId": 11, "startPosition": 6, "endPosition": 9 } ],
  "understanding": "LOW", "previousHomeworkResult": "NOT_DONE", "nextHomework": "9강 복습", "observationMemo": null
}
```

응답:

```json
{ "sessionId": 1199, "reportRecalculated": true }
```

- 진행 중 사이클 · 리포트 없이 종료한 사이클: 기록 · 진도만 바꾼다. `reportRecalculated: false`.
- 정산됐고 리포트가 발송 전: 리포트의 숙제 수행률 · 이해도 · 진도 표를 다시 계산하고(회차 수 · 직전 수행률은 그대로) 코멘트 확인을 해제한다(`reviewed: false`, 다시 확인해야 발송). `reportRecalculated: true`.
- 리포트를 발송함: 기록만 바꾸고 리포트 · 교육비는 그대로다. 고치기 전 원본 기록은 남기지 않는다(정정 기록은 릴리즈 이후, #158). `reportRecalculated: false`.
- 진도만 고쳐도 기록 행의 수정 시각이 바뀌어, 코멘트 조회의 `recordChanged`('기록이 바뀌었어요')에 잡힌다.

| 상황 | HTTP | code |
| --- | --- | --- |
| 필드 검증 실패 (`result`에 필드별 메시지) / enum 오류 (`result: null`) | 400 | `COMMON400` |
| 시작 > 끝 진도 | 400 | `RECORD400_3` |
| 교재 없음 · 다른 과외 교재 / 회차 없음 · 삭제된 과외 · 남의 과외 | 404 | `RECORD404_3` / `RECORD404_4` |
| 기록하지 않은 회차 (보강 예정 · 휴강) | 409 | `RECORD409_6` |
| 수업을 종료한 과외의 기록 (보기만 가능) | 409 | `TUTORING409_2` |

## 휴강

### 휴강 저장 — `POST /api/v1/tutorings/{tutoringId}/cancellations` (`201`, `SESSION201_1`)

회차 하나를 휴강으로 저장한다. 휴강 시트(T-10) [완료]에서 부르고, 응답은 휴강 완료 화면에 쓴다. 카톡은 보내지 않는다.

| 요청 필드 | 필수 | 제약 |
| --- | --- | --- |
| `sessionId` | 조건부 | 저장된 회차 (보강 · 시간 변경) |
| `scheduleId` · `originalDate` | 조건부 | 저장 전 정규 회차. `yyyy-MM-dd`, 일정 요일 · 적용 기간 · 과외 기간 안. 미래 날짜도 된다 |
| `cancelReason` | O | `STUDENT_SAME_DAY`(학생 당일 취소) / `STUDENT_ADVANCE`(학생 사전 취소) / `TEACHER`(선생님 사정) / `HOLIDAY`(공휴일) |

`sessionId` 또는 (`scheduleId`, `originalDate`) 중 하나만 보낸다.

```json
{ "scheduleId": 31, "originalDate": "2026-10-14", "cancelReason": "TEACHER" }
```

응답:

```json
{
  "sessionId": 1201,
  "cancelReason": "TEACHER",
  "isRecognized": false,
  "recognizedCount": 0,
  "settlementSessionCount": 8,
  "canRequestMakeup": true,
  "settlement": { "settled": false, "cycleId": null, "reportId": null, "invoiceId": null }
}
```

- 저장 전 정규 회차면 CANCELED 행을 만들고, 저장된 SCHEDULED 행이면 새 행 없이 그 행을 CANCELED로 바꾼다.
- `isRecognized`: `STUDENT_SAME_DAY`이고 진행 중 사이클 정책의 `same_day_cancel_recognized`가 TRUE일 때만 true (P0 정책은 항상 FALSE). 인정 휴강은 진행 중 사이클에 들어가고, 미인정 휴강은 `cycle_id`가 NULL이다.
- `recognizedCount` · `settlementSessionCount`: 진행 중 사이클의 인정 회차 / 정산 회차 ('인정 회차는 그대로 0/8'). 인정 휴강이면 이번 휴강을 포함한다. 정산했으면 방금 닫은 사이클 기준.
- `canRequestMakeup`: [보강 조율하기]를 보여 줄지. 미인정 휴강이고 카톡을 받을 수 있는 학부모(초대 수락 전 포함, 보강 요청과 같은 기준)가 있을 때 true (사유 무관). false이면서 미인정이면 '학부모 연락처 동의 후 보강 날짜를 물어볼 수 있어요.'를 보여 준다.
- `settlement`: 기록 저장 응답과 같은 형식. 인정 휴강으로 정산 회차에 닿았을 때만 같은 트랜잭션에서 정산하고 `settled: true`.

| 상황 | HTTP | code |
| --- | --- | --- |
| 회차 지정 방식 조합 오류 (`result.lessonRef`) / `cancelReason` 없음 (`result.cancelReason`) / 날짜 형식 · enum 오류 (`result: null`) | 400 | `COMMON400` |
| 과외(없음 · 삭제 · 남의 과외) | 404 | `RECORD404_1` |
| 회차 없음 · 다른 과외의 회차 · 일정에 없는 날짜 | 404 | `SESSION404_1` |
| 이미 기록한 회차 / 이미 휴강한 회차 / 정산된 날짜 (마지막 정산 사이클의 마지막 인정 날짜 이하) | 409 | `SESSION409_1` / `_2` / `_3` |
| 인정 휴강인데 진행 중 사이클 없음 | 409 | `RECORD409_2` |
| 정산할 정책 없음 (데이터 이상) | 500 | `SETTLEMENT500_1` |

동시 요청은 고려하지 않는다. 같은 저장 전 회차를 동시에 휴강하면 늦은 요청은 유니크 제약으로 `COMMON500`.

---

## 수업 시간 바꾸기 (5.2.4)

일정 탭 [조율] → [시간만 바꾸기] → T-35 시트. 한 회차의 **시작 시각만** 바꾸고(길이 그대로, 날짜는 그대로) 학부모에게 카톡으로 알린다. 회차 수 · 정산에는 영향이 없다. 날짜까지 바꾸려면 휴강 + 보강이다.

| 메서드 | 경로 | 코드 | 설명 |
| --- | --- | --- | --- |
| `GET` | `/api/v1/tutorings/{tutoringId}/time-change-options?sessionId=` 또는 `?scheduleId=&originalDate=` | `SESSION200_1` | 시간 칩 |
| `POST` | `/api/v1/tutorings/{tutoringId}/time-changes` | `SESSION201_2` (201) | 시간 바꾸기 요청 (회차는 아직 그대로) |
| `POST` | `/api/v1/time-changes/{timeChangeId}/apply` | `SESSION200_2` | 보냈어요 → 회차에 반영 |

**흐름 (ERD session_time_changes)**

1. 칩을 조회한다. **학부모가 초대를 수락하기 전에도 시간을 바꿀 수 있다** (휴강도 같다. 수락이 필요한 것은 보강 후보 보내기뿐이다, #230). `hasAcceptedParent`는 참고용이고 `false`여도 막지 않는다.
2. [00:00로 바꾸고 카톡으로 알리기] → `POST /time-changes`가 `REQUESTED`를 만든다. 같은 회차에 남은 `REQUESTED`는 `CANCELED`로 대체된다.
3. `POST /api/v1/shares` `{ "kind": "TIME_CHANGE", "sourceId": timeChangeId, "participantId": … }`로 카톡 공유 창을 연다.
4. 보냈으면 `POST /time-changes/{id}/apply`를 부른다. 이때 회차 시각이 바뀌고(`APPLIED`), 공유 기록은 `SENT`(`MANUAL`)가 된다. **공유 창을 닫았으면 부르지 않는다**('아직 안 바꿨어요'). 요청은 `REQUESTED`로 남고, daily `pendingTimeChange`가 `true`다.

**칩 응답**

```json
{ "date": "2026-12-16", "startTime": "18:00", "endTime": "19:30", "options": ["09:00", "09:30", "…", "16:30", "17:00", "18:30", "21:00", "21:30", "22:00"], "hasAcceptedParent": true }
```

`options`는 09:00~22:00 30분 단위에서 아래 시각을 뺀 것이다. 피그마처럼 지금 시각 주변 몇 개만 보여 줄지는 프론트가 정한다.
- 지금 시각
- 새 길이로 자정을 넘기는 시각
- 오늘이면 지난 시각
- 같은 날 선생님의 다른 수업(휴강 제외)과 겹치는 시각. 끝과 시작이 맞닿는 것은 괜찮다.

**요청 본문**

```json
{ "scheduleId": 7, "originalDate": "2026-12-16", "startTime": "19:00" }
```

`sessionId`(저장된 회차: 보강 · 이미 시간을 바꾼 회차) 또는 (`scheduleId`, `originalDate`)(저장 전 정규 회차) 중 하나와 `startTime`(`HH:mm`)을 보낸다.

**요청 · 반영 응답**

```json
{ "timeChangeId": 90, "sessionId": null, "date": "2026-12-16", "beforeStartTime": "18:00", "beforeEndTime": "19:30", "afterStartTime": "19:00", "afterEndTime": "20:30", "status": "REQUESTED" }
```

- 반영하면 `status: "APPLIED"`가 되고, `sessionId`에 바뀐 회차가 담긴다.
  - 저장 전 정규 회차는 이때 예정(`SCHEDULED`) 행이 생긴다. 반복 일정과 원래 날짜는 그대로이고, 시각은 바뀐 값이며, `time_changed_at`이 남는다. 그 뒤로 이 회차의 기록 · 휴강 · 시간 바꾸기는 `sessionId`로 한다(`RECORD409_5`).
  - 저장된 회차는 그 행의 시각만 바뀐다.
- daily의 `timeChanged`가 `true`('· 시간 변경')가 되고, 캘린더 구독 피드에도 바뀐 시각이 나간다.
- 카카오 공유 웹훅으로 보낸 것이 확인돼도 같은 검사로 반영한다 ([보냈어요]를 누르지 않은 경우). 이미 반영된 요청에 반영을 다시 부르면 409 대신 반영 결과(`APPLIED`)를 돌려준다.

**검사** (요청 때, 반영 때 다시)

반영 때 검사에 걸리면 회차를 바꾸지 않는다. 요청은 `CANCELED`가 되고 409를 낸다.

| 상황 | HTTP | code |
| --- | --- | --- |
| 회차 참조가 하나가 아님 · `startTime` 없음 | 400 | `COMMON400` |
| 30분 단위 · 09:00~22:00 아님 · 지금 시각과 같음 · 오늘 지난 시각 · 자정 넘김 | 400 | `SESSION400_1` |
| 과외 · 회차 없음, 남의 과외 | 404 | `SESSION404_1` |
| 시간 바꾸기 요청 없음 · 남의 요청 (반영 · 공유) | 404 | `SESSION404_2` |
| 기록 · 휴강한 회차, 지난 날짜, 이미 시작한 오늘 회차 | 409 | `SESSION409_4` |
| 같은 날 다른 수업과 겹침 | 409 | `SESSION409_5` |
| 대체 · 취소된 요청 (반영), 이미 반영 · 대체 · 취소된 요청 (공유) | 409 | `SESSION409_7` |
