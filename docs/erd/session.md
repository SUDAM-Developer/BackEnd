# ERD — 수업

> 공통 규칙 · 테이블 목록 · 관계도: [README](./README.md)

## 5. 수업 도메인

**예정 회차는 저장하지 않고 tutoring_schedules로 매번 계산해요.** 기록 · 휴강 · 보강 · 추가 · 시간 변경이 생긴 회차만 sessions에 저장해요. 8주치 사전 생성과 매일 배치는 없어요.

예정 회차 계산: 적용 기간 안에서 요일이 맞는 날짜를 만들고, 같은 (schedule_id, original_date)의 sessions 행이 있는 날짜는 그 행으로 바꿔요. 일정 탭(5.1.1), 수업 카드(3.1.1), 미기록(4.3.3), 기록 알림(3.1.2), 보강 후보 검사(5.2.2), 시간 바꾸기 검사(5.2.4), 캘린더 구독 피드(5.1.2 · 9.2.3)가 모두 이 계산기 하나를 써요.

#### 예정 회차 계산기 구현 메모 (팀 결정, 위 설명보다 우선)

계산기: `com.sudam.domain.session.service.LessonCalendar`. 규칙은 순수 함수 `LessonExpander`(펼치기)와 `CycleTimeline`(사이클 번호 · 예측)에 있어요. 담당: 정홍준.

- 공개 메서드: `lessonsOf(과외들, from, to)` · `teacherLessons(teacherId, from, to)`(ACTIVE · 미삭제 과외) · `findTeacherLessonsOn(teacherId, date)` → `LessonSlot` 목록, `findLesson(과외, LessonRef)` → 회차 하나(sessionId 또는 scheduleId + originalDate), `timelines(과외들, until)` → 과외별 `CycleTimeline`. 겹침 검사는 `LessonSlot.overlaps(start, end)`(끝과 시작이 맞닿으면 겹치지 않음).
- 펼치기: 일정 적용 기간 · 과외 생성일 ~ 종료일(포함) 안에서 요일로 만들어요. 마지막 정산 사이클의 마지막 인정 날짜까지는 계산 회차를 만들지 않아요(저장 행은 그대로 나와요). `findLesson`은 이 정산 잠금을 보지 않아서, 기록 · 휴강 API가 '일정에 없는 날짜'와 '이미 정산된 날짜'를 따로 검사해요.
- 덮어쓰기: 저장 행은 session_date 또는 original_date가 기간 안인 것을 읽어요. [그 수업으로]처럼 날짜를 옮긴 기록은 원래 날짜의 예정 회차를 지우고 기록 날짜에 나와요. 정규 기록 행은 시각을 저장하지 않으므로 반복 일정 시각으로 채워요.
- 정렬: session_date → start_time(NULL 뒤) → 저장 회차 id → 일정 id (계산 회차는 id가 없어 저장 회차 뒤).
- 사이클 번호: 인정 회차는 소속 사이클 안 정렬 순서, 미인정 휴강은 날짜로 소속만(번호 없음), 오늘 이후 SCHEDULED(계산 + 저장된 보강 · 시간 변경)는 규칙 7로 예측해요. **지난 미기록 회차는 '지금 기록하면 될 번호'(진행 중 인정 수 + 1)이고 예측 순번은 차지하지 않아요.** `startsNewCycle`은 진행 중 사이클 다음 사이클의 첫 예측 회차에만 true예요.
- `timeChanged`는 `sessions.time_changed_at`이 있으면 true예요 (#119).
- [그 수업으로] · [추가 회차로] (#170): 기록 저장 `recordDate`로 만들어요. [그 수업으로]는 정규 회차만 예정일 ±3일 안으로 옮기고(보강은 original_date가 없어 제외), 시간을 바꾼 저장 행은 session_date만 바꿔요. 추가 회차는 T-10에 시각 입력이 없어 start_time · end_time이 NULL이고, 정렬 규칙에서 그날 맨 뒤로 가요. 기록 화면 `record-form?date=`가 그날 기록한 회차와 ±3일 안 가장 가까운 미기록 정규 회차를 알려 줘요.

| 상황 | sessions에 생기는 행 |
| --- | --- |
| 반복 일정 수업을 기록 | schedule_id + original_date, status = COMPLETED |
| 반복 일정 수업을 휴강 | schedule_id + original_date, status = CANCELED |
| 4.1.1 [그 수업으로] (±3일 연결) | original_date = 예정일, session_date = 기록 날짜 |
| 4.1.1 [추가 회차로] | session_type = EXTRA, schedule_id = NULL |
| 보강 확정 (학부모가 후보 선택) | session_type = MAKEUP, status = SCHEDULED, schedule_id = NULL |
| 수업 시간 바꾸기 (5.2.4, P0) | 반복 일정 회차면 schedule_id + original_date, session_date = original_date, status = SCHEDULED, start_time · end_time = 바뀐 시각, time_changed_at. 이미 저장된 회차(보강 등)면 그 행의 시각만 바꿈 |
| 날짜 이동 | 없음. 날짜까지 바꾸면 휴강 + 보강으로 처리 (5.2.4 비고) |
| 요일 변경 (P1) | sessions 변화 없음. 기존 일정 행에 effective_to, 새 일정 행 추가 |

### 회차 · 사이클 계산 규칙

명세 ‘회차 세기’(날짜순으로 인정 회차를 하나씩, 미인정 휴강은 건너뜀)를 아래 규칙으로 계산해요. 번호 · 기간 · 소속은 모두 저장하지 않아요.

1. **정렬 기준**: session_date → start_time(NULL은 뒤로) → id. 같은 날 정규 · 보강 · 추가 회차가 겹쳐도 순서가 고정돼요. 모든 번호 · 기간 · 예정 계산이 이 순서를 써요.
2. **회차 번호**: 인정 회차(is_recognized = TRUE)만 대상.

```sql
SELECT id, session_date,
  ROW_NUMBER() OVER (PARTITION BY cycle_id
    ORDER BY session_date, start_time IS NULL, start_time, id) AS no_in_cycle,
  ROW_NUMBER() OVER (
    ORDER BY session_date, start_time IS NULL, start_time, id) AS no_total
FROM sessions
WHERE tutoring_id = ? AND is_recognized = TRUE;
```

1. **사이클 기간**: 사이클 k = (사이클 k−1의 마지막 인정 날짜, 사이클 k의 마지막 인정 날짜]. 진행 중 사이클은 마지막 정산 사이클의 마지막 인정 날짜 다음 날부터예요. 화면 표기(1회차 날짜 ~ 마지막 회차 날짜)는 cycle_id별 MIN · MAX(session_date).
2. **소속 사이클**: cycle_id가 있는 행은 그 값. 미인정 휴강처럼 cycle_id가 NULL인 행은 3의 기간으로 판단해요.
3. **정산 회차를 줄였을 때** (2.5.1 ‘이번 사이클부터’): 인정 회차가 새 정산 회차보다 많으면 즉시 정산하면서, 정렬 기준으로 정산 회차번째 다음 회차들의 cycle_id를 새 사이클로 옮겨요. 옮긴 수가 새 사이클 정산 회차 이상이면 정산을 반복해요.
4. **미기록 범위** (4.3.3): 예정 회차 중 날짜가 ‘마지막 정산 사이클의 마지막 인정 날짜’ 이후이고 오늘 이전인 것만 미기록이에요. 그 이전 날짜는 기록 · 휴강이 막혀 있으니(4.1.1) 미기록에서도 빼요. 과외 생성일과 일정 effective_from 이전 날짜도 빼요.
5. **예정 회차의 사이클 예측** (5.1.1): 남은 회차 = 정산 회차 − 진행 중 사이클 인정 수. 오늘 이후 예정 회차(계산) + 저장된 SCHEDULED 행을 정렬 기준으로 세어, 남은 회차를 넘으면 다음 사이클이에요. 다음 사이클의 정산 회차는 tutoring_policies 이력으로 정해요.

명세 예시(8회차 정산)를 행으로 옮기면 이래요.

| 순서 | sessions 행 | is_recognized | cycle_id | 사이클 안 번호 |
| --- | --- | --- | --- | --- |
| 1~6번째 수업 | 정규 COMPLETED | TRUE | 1 | 1~6 |
| 7번째 예정일 | 정규 CANCELED (미인정) | FALSE | NULL (기간상 사이클 1) | 세지 않음 |
| 다음 정규 | 정규 COMPLETED | TRUE | 1 | 7 |
| 그다음 정규 | 정규 COMPLETED | TRUE | 1 | 8 → 정산, 사이클 2 생성 |
| 그 뒤 보강 | MAKEUP COMPLETED | TRUE | 2 | 1 (새 사이클 시작일) |

### cycles (수업 사이클)

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `id` | BIGINT UNSIGNED | PK |  |
| `tutoring_id` | BIGINT UNSIGNED | FK → tutorings |  |
| `cycle_no` | INT UNSIGNED | NOT NULL | 1부터 |
| `status` | ENUM(‘IN_PROGRESS’,‘SETTLED’) | NOT NULL | 진행 중은 과외당 1개 |
| `in_progress_key` | TINYINT | 생성 컬럼 | IF(status = ‘IN_PROGRESS’, 1, NULL) STORED |
| `started_at` | DATETIME | NOT NULL | 사이클이 열린 시각 |
| `settled_at` | DATETIME | NULL | 정산 실행 시각 |
- 제약: UNIQUE(tutoring_id, cycle_no), UNIQUE(tutoring_id, in_progress_key). 정산 실행이 두 번 동시에 돌아도 진행 중 사이클이 두 개 생기지 않아요. 기간은 인정 회차 MIN(session_date) ~ MAX(session_date)로 계산해요.

#### 사이클 구현 메모 (팀 결정, 위 표보다 우선)

엔티티: `com.sudam.domain.cycle.entity.Cycle`. 담당: 정홍준 (11/14 변경).

- `tutoring_id`는 `@ManyToOne(LAZY)` 연관관계예요. `status`는 `CycleStatus`(IN_PROGRESS · SETTLED)를 `@Enumerated(STRING)`으로 저장해요. UNSIGNED는 붙이지 않았어요 (과외 · 참여자 · 교육비 도메인과 같음).
- 제약은 UNIQUE(tutoring_id, cycle_no)(`uk_cycles_tutoring_cycle_no`)만 만들어요.
- `in_progress_key` 생성 열과 UNIQUE(tutoring_id, in_progress_key)는 아직 마이그레이션에 추가하지 않았어요(별도 이슈). 대신 **과외 행 잠금**으로 '진행 중 사이클은 과외당 1개'를 지켜요: 사이클을 열고 닫는 모든 쪽 — 과외 만들기(사이클 1) · 정산 실행 · 수업 종료 · 수업료 변경 — 은 같은 트랜잭션에서 먼저 `TutoringRepository.findByIdForUpdate`(SELECT … FOR UPDATE)로 과외 행을 잠근 뒤 진행 중 사이클을 조회 · 변경해요. 아래 '정산 실행'의 '진행 중 사이클을 잠그고'도 이 과외 행 잠금으로 구현해요.
- 메서드: `Cycle.open(tutoring, cycleNo, startedAt)` → IN_PROGRESS, `settle(settledAt)` → SETTLED (이미 정산됐으면 `CYCLE409_1`), `isInProgress()`.
- **사이클 열기는 `com.sudam.domain.cycle.service.CycleOpener.openNext(tutoring, startedAt)` 하나로 해요** (#59). 과외 만들기(사이클 1)와 정산 실행(다음 사이클)이 부르고, `Cycle.open`을 직접 부르는 곳은 이 서비스와 시드뿐이에요.
  - 마지막 사이클(번호가 가장 큰 행)이 없으면 1번, SETTLED면 그 번호 + 1로 열어요. IN_PROGRESS면 `CYCLE409_2`를 던지고 저장하지 않아요.
  - `MANDATORY`라 부르는 쪽의 트랜잭션에 참여만 해요. 과외 행 잠금은 부르는 쪽이 먼저 해요 (잠금이 보호할 범위가 사이클 열기보다 넓어서).
  - 상태가 아니라 번호로 마지막 행을 고르는 이유: 정산은 같은 트랜잭션에서 `settle()`한 직후 부르는데, 번호는 `settle()`로 바뀌지 않아 flush 여부와 관계없이 같은 행이 골라지고, 돌아온 객체는 영속성 컨텍스트의 그 객체라 SETTLED가 그대로 보여요.
  - `startedAt`은 부르는 쪽이 `Clock`으로 만들어 넘겨요. 정산은 `settle(now)`와 같은 `now`를 넘겨 두 사이클의 경계를 맞춰요.
- 레포지토리 `CycleRepository`: `findByTutoringIdAndStatus`(진행 중 사이클은 IN_PROGRESS로 조회), `findByTutoringIdAndCycleNo`, `findTopByTutoringIdOrderByCycleNoDesc`(마지막 사이클, 사이클 열기용), `findAllByTutoringIdOrderByCycleNo`.
- 회차(`sessions.cycle_id`)는 이 엔티티를 `@ManyToOne(LAZY)`로 참조해요. 교육비의 `billed_cycle_id`는 아직 숫자 열이에요(교육비 구현 메모).

### sessions (수업 회차)

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `id` | BIGINT UNSIGNED | PK |  |
| `tutoring_id` | BIGINT UNSIGNED | NOT NULL, FK → tutorings |  |
| `cycle_id` | BIGINT UNSIGNED | NULL, FK → cycles | 소속 사이클. 기록(COMPLETED) · 인정 휴강은 저장 시점의 진행 중 사이클. 미인정 휴강과 예정 행(보강 · 시간 변경)은 NULL이고 소속은 날짜로 계산 |
| `schedule_id` | BIGINT UNSIGNED | NULL, FK → tutoring_schedules | 반복 일정에서 나온 회차만 |
| `session_type` | ENUM(‘REGULAR’,‘MAKEUP’,‘EXTRA’) | NOT NULL | 정규 / 보강 / 추가 |
| `status` | ENUM(‘SCHEDULED’,‘COMPLETED’,‘CANCELED’) | NOT NULL | 저장되는 SCHEDULED는 보강 예정과 시간을 바꾼 회차뿐 |
| `session_date` | DATE | NOT NULL | 실제 날짜 |
| `start_time / end_time` | TIME | NULL | 시간을 바꾸면 바뀐 시각 (수업 길이는 그대로) |
| `time_changed_at` | DATETIME | NULL | 수업 시간 바꾸기 적용 시각. 값이 있으면 달력 · 목록에 ‘· 시간 변경’ (5.1.1, 5.2.4) |
| `original_date` | DATE | NULL | 반복 일정상 원래 날짜. 4.1.1 [그 수업으로]이면 예정일, session_date는 기록 날짜 |
| `is_recognized` | BOOLEAN | NULL | 인정 회차 여부 |
| `cancel_reason` | ENUM(‘STUDENT_SAME_DAY’,‘STUDENT_ADVANCE’,‘TEACHER’,‘HOLIDAY’) | NULL | 학생 당일 취소 / 학생 사전 취소 / 선생님 사정 / 공휴일 |
| `canceled_at` | DATETIME | NULL |  |
| `created_at / updated_at` | DATETIME | NOT NULL |  |
- 제약: UNIQUE(schedule_id, original_date), INDEX(tutoring_id, session_date), INDEX(cycle_id, is_recognized, session_date).
- 앱 검증: 기록 · 휴강 날짜는 직전 정산 사이클의 마지막 인정 회차 날짜보다 늦어야 함 (4.1.1 ‘이미 정산된 사이클의 날짜 선택 불가’). 이미 기록한 회차는 휴강할 수 없음(5.2.1).
- 인정 여부: 기록 · 보강 기록은 TRUE. 휴강은 사유가 STUDENT_SAME_DAY이고 정책의 same_day_cancel_recognized가 TRUE일 때만 TRUE, 나머지는 FALSE (2.2.5).
- 시간을 바꾼 회차를 나중에 기록하면 같은 행이 COMPLETED로 바뀌고 time_changed_at은 남아요.
- cycle_id를 미인정 휴강에 넣지 않는 이유: 다음 주 수업을 미리 휴강한 뒤 그 사이 정산이 되면, 처리 시점 사이클에 휴강이 잘못 잡혀요.
- 구현 메모 (팀 결정, 위 표보다 우선): 엔티티는 `com.sudam.domain.session.entity.Session`이에요. `cycle_id`는 `Cycle` 연관관계(`@ManyToOne(LAZY)`, NULL 허용)예요. `time_changed_at`은 시간 바꾸기(#119, V9)에서 추가했어요. 저장 전 정규 회차의 시간 바꾸기는 `Session.scheduleTimeChangedRegular`(REGULAR · SCHEDULED · 바뀐 시각), 저장된 회차는 `changeTime`(시각만)이에요. `cancel_reason` · `canceled_at`은 휴강(#91, V3)에서 추가했고 enum은 `CancelReason`이에요. 생성은 정적 팩토리로만 해요: 정규 회차 기록 `Session.completeRegular`(REGULAR · COMPLETED · 인정 회차), 저장 전 정규 회차 휴강 `Session.cancelRegular`(REGULAR · CANCELED). 저장된 SCHEDULED 행의 휴강은 `cancel`, 기록은 `complete`(COMPLETED · 인정 회차 · 진행 중 사이클, 날짜 · 시각은 그대로)로 상태를 바꿔요. UNSIGNED는 붙이지 않았어요.

### makeup_requests (보강 요청)

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `id` | BIGINT UNSIGNED | PK |  |
| `canceled_session_id` | BIGINT UNSIGNED | NOT NULL, UNIQUE, FK → sessions | 미인정 휴강 회차(사유 무관). 휴강 1건당 요청 1건 |
| `status` | ENUM(‘SENT’,‘SELECTED’,‘OTHER_DATE_REQUESTED’) | NOT NULL | 선택 대기 / 선택됨 / 다른 날짜 요청 |
| `candidates` | JSON | NOT NULL | 선생님이 고른 후보 1~3개 [{“date”:“2026-11-20”,“startTime”:“18:00”}, …]. 종료 시각 = 시작 + 원래 수업 길이 |
| `candidates_sent_at` | DATETIME | NOT NULL | 지금 후보를 보낸 시각. 다시 보내면 갱신하고 이전 카드의 후보는 비활성 (9.3.1) |
| `send_count` | TINYINT UNSIGNED | NOT NULL, DEFAULT 1 | 후보를 보낸 횟수 |
| `other_date_requested_at` | DATETIME | NULL | 학부모 [다른 날짜 요청] 시각 |
| `selected_by` | BIGINT UNSIGNED | NULL, FK → participants | 먼저 고른 학부모 |
| `selected_at` | DATETIME | NULL |  |
| `makeup_session_id` | BIGINT UNSIGNED | NULL, UNIQUE, FK → sessions | 선택 후 생긴 보강 회차 |
| `created_at / updated_at` | DATETIME | NOT NULL |  |
- 후보 검사 (5.2.2, 프론트와 서버 같은 규칙): 날짜는 오늘 다음 날부터, 시각은 09:00~22:00 30분 단위, 후보끼리 같은 날짜 · 시각 중복 금지, 선생님의 모든 과외 수업(휴강 제외, 예정 회차 계산 포함)과 시작 시각이 같으면 금지. 수업 길이 겹침까지는 막지 않아요(명세 ‘백엔드 판단’ → 같은 시작 시각만).
- 학부모 선택: UPDATE … SET status = ‘SELECTED’ WHERE id = ? AND status = ‘SENT’. 영향받은 행이 0이면 409 ALREADY_SELECTED. 같은 트랜잭션에서 보강 회차(sessions, MAKEUP, SCHEDULED) 생성 후 makeup_session_id 연결. 지난 날짜 후보는 고를 수 없어요.
- [다른 날짜 요청] → OTHER_DATE_REQUESTED + 선생님 푸시. 선생님이 후보를 다시 보내면 candidates · candidates_sent_at을 바꾸고 SENT로 돌아가요.
- 48시간 무응답은 link_shares.sent_at으로, 후보 만료(모두 지남)는 조회 시점에 계산해요. 수업 종료(7.1.2) 때 선택 대기 · 다른 날짜 요청 상태의 요청은 삭제해요. 구현 메모 (#132): 종료 때 저장된 예정(SCHEDULED) 회차를 FK 순서(그 회차의 session_time_changes → makeup_session으로 가진 makeup_requests → sessions)로 지워요. 종료한 과외는 `LessonCalendar.findLesson`이 회차를 찾지 않아 새 기록이 막혀요.
- 구현 메모 (팀 결정, 위 표보다 우선): 엔티티는 `com.sudam.domain.makeup.entity.MakeupRequest`, 테이블은 V4(#92)에서 만들었어요. `send_count`는 읽는 곳이 없어 만들지 않았어요(후보 다시 보내기 #172에서도 읽는 곳이 없어 넣지 않음). `candidates` 원소는 `MakeupCandidate`(`date` · `startTime` · `endTime`)로 종료 시각까지 저장해요. 생성은 `MakeupRequest.send`(SENT), 학부모 답변은 `select`(→ SELECTED, 보강 회차 `Session.scheduleMakeup`) · `requestOtherDate`(→ OTHER_DATE_REQUESTED, 재요청은 그대로)예요 (#94). **위 '학부모 선택'의 조건부 UPDATE는 쓰지 않고 상태를 엔티티에서 검사해요.** 학부모 답변과 후보 다시 보내기(#172)는 `MakeupRequestRepository.findByIdForUpdate`로 요청 행을 잠근 뒤 바꿔서, 두 학부모의 동시 선택 · 다시 보내기와 답변이 겹쳐도 서로 덮어쓰지 않아요. 후보 만료는 날짜가 아니라 시작 시각 기준이에요. 이미 답한 요청의 409는 `ALREADY_SELECTED` 대신 `MAKEUP409_4` 하나예요. UNSIGNED는 붙이지 않았어요.
- 구현 메모 (#172): 후보 다시 보내기는 `MakeupRequest.resend`예요. `OTHER_DATE_REQUESTED`이거나 후보가 모두 지난 `SENT`만 받고(남은 후보가 있으면 `MAKEUP409_5`, 확정이면 `MAKEUP409_4`), candidates · candidates_sent_at을 바꾸고 SENT로 돌려요. other_date_requested_at은 지우지 않아요 — 발송 기록 '확인함'이 '그 공유 뒤에 다른 날짜를 요청했는지'를 이 값으로 판단해요.
- 구현 메모 (#190): 홈 '보강 답변 확인'과 후보 다시 보내기 허용 조건은 같은 판단 `MakeupRequest.needsReplyCheckAt(now, lastSharedAt)`이에요. 다른 날짜 요청 · 후보 모두 지남 · 48시간 무응답이면 true예요. 48시간은 위 규칙대로 link_shares.sent_at(보낸 MAKEUP 공유의 최댓값, `LinkShareRepository.findLastMakeupSentAt`)이고, candidates_sent_at 이전에 보낸 공유는 세지 않아서 후보를 다시 보낸 직후에는 잡히지 않아요. 그래서 #172의 '남은 후보가 있으면 MAKEUP409_5'는 '남은 후보가 있고 48시간이 안 지났으면'으로 좁아졌어요.

### teacher_events (선생님 일정)

`UT 이후`

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `id` | BIGINT UNSIGNED | PK |  |
| `teacher_id` | BIGINT UNSIGNED | NOT NULL, FK → teacher_profiles |  |
| `tutoring_id` | BIGINT UNSIGNED | NULL, FK → tutorings | ’학생 없이’면 NULL |
| `category` | ENUM(‘EXAM’,‘TEXTBOOK_FEE’,‘BIRTHDAY’,‘CONSULT’,‘ETC’) | NOT NULL | 학교 시험 / 교재비 / 생일 / 상담 / 기타 |
| `category_other` | VARCHAR(20) | NULL | ‘기타’ 직접 입력. 다른 종류면 NULL. 학부모 링크 · 캘린더 피드에는 보내지 않음 |
| `event_date` | DATE | NOT NULL | 날짜 (하루) |
| `memo` | VARCHAR(40) | NULL | 메모 40자. 학부모 링크에는 보내지 않음 |
| `share_with_parent` | BOOLEAN | NOT NULL, DEFAULT FALSE | ‘학부모님 링크에도 보이기’. 학생을 고른 경우만 TRUE 가능. 기본값: 시험 · 상담 TRUE, 교재비 · 생일 · 기타 FALSE |
| `created_at / updated_at` | DATETIME | NOT NULL |  |
| `deleted_at` | DATETIME | NULL | 삭제하면 학부모 링크 · 캘린더 피드에서도 사라짐 |
- 제약: INDEX(teacher_id, event_date), INDEX(tutoring_id, share_with_parent, event_date).
- 공유를 켜고 저장하면 발송 기록 ‘일정 공유 · 종류’(채널 ‘링크 화면’)를 남겨요 (link_shares, kind = EVENT_SHARE). 학부모 링크에는 종류 · 날짜만, 회차 · 정산에는 영향 없음.
- 일정에는 제목이 없어요. 종류(기타는 직접 입력) · 날짜 · 학생 · 메모 · 공유 여부만 저장해요 (5.1.3).
- 구현 메모 (#117, V8): 엔티티 `com.sudam.domain.schedule.entity.TeacherEvent`.
- 구현 메모 (#236, V22): `category_other` 추가. 그전 ‘기타’ 내용은 메모에 함께 저장돼 있고 옮기지 않았어요.
- 구현 메모 (#137): 학부모 링크 '다가오는 일정'(`upcoming[]`의 `SHARED_EVENT`)과 학부모 캘린더 피드가 `TeacherEventRepository.findSharedIn`(이 과외 · 공유 켬 · 삭제 제외)을 써요.

### session_time_changes (수업 시간 바꾸기)

`UT 이후`

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `id` | BIGINT UNSIGNED | PK |  |
| `tutoring_id` | BIGINT UNSIGNED | NOT NULL, FK → tutorings |  |
| `schedule_id` | BIGINT UNSIGNED | NULL, FK → tutoring_schedules | 반복 일정 회차를 바꿀 때 |
| `session_id` | BIGINT UNSIGNED | NULL, FK → sessions | 이미 저장된 회차(보강 등)를 바꿀 때, 또는 적용 후 생긴 회차 |
| `target_date` | DATE | NOT NULL | 그 회차 날짜 (반복 일정이면 original_date) |
| `before_start_time / before_end_time` | TIME | NOT NULL | 바꾸기 전 |
| `after_start_time / after_end_time` | TIME | NOT NULL | 바꾼 뒤 (30분 단위, 길이는 그대로) |
| `status` | ENUM(‘REQUESTED’,‘APPLIED’,‘CANCELED’) | NOT NULL | 공유 창 열림 / 카톡 보냄(웹훅) → 적용 / 다른 요청으로 대체 |
| `applied_at` | DATETIME | NULL |  |
| `created_at` | DATETIME | NOT NULL |  |
- 흐름 (5.2.4): [00:00로 바꾸고 카톡으로 알리기] → 이 행 REQUESTED + 공유 기록(link_shares, kind = TIME_CHANGE, source = 이 행) → 공유 웹훅이 오면 같은 트랜잭션에서 sessions에 반영하고 APPLIED. 공유 창을 닫으면(웹훅 없음) 아무것도 바뀌지 않아요 (‘아직 안 바꿨어요’).
- 같은 회차에 REQUESTED가 남아 있는데 다시 요청하면 이전 행은 CANCELED.
- 선생님이 보냈어요로 표시해도 웹훅과 똑같이 적용해요. 적용할 때 아래 검사를 다시 해서, 그사이 기록 · 휴강됐거나 다른 수업과 겹치면 적용하지 않고 CANCELED로 바꿔요.
- 검사: 지난 회차 · 오늘 이미 지난 시각 불가, 지금 시각과 같으면 불가, 같은 날 선생님의 다른 수업과 시간이 겹치면 불가, 초대 미수락이면 불가.
- 구현 메모 (#119, V9): 엔티티 `SessionTimeChange`(created_at · updated_at은 공통 규칙대로). 웹훅 전이라 선생님 확인 `POST /api/v1/time-changes/{id}/apply`가 반영하고 같은 트랜잭션에서 공유 기록을 SENT(MANUAL)로 바꿔요. 반영 검사에 걸리면 CANCELED를 남기고 409(롤백하지 않음). 시간은 09:00~22:00 30분 단위, 자정을 넘기지 않아요. API는 [docs/api/record.md](../api/record.md#수업-시간-바꾸기-524).

### calendar_subscriptions (캘린더 구독)

`UT 이후`

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `id` | BIGINT UNSIGNED | PK |  |
| `owner_type` | ENUM(‘TEACHER’,‘PARTICIPANT’,‘PLAN’) | NOT NULL | 선생님 본인(5.1.2) / 학부모 링크(9.2.3) / 수업 계획서 화면(9.2.5) |
| `teacher_id` | BIGINT UNSIGNED | NULL, FK → teacher_profiles | TEACHER일 때 |
| `participant_id` | BIGINT UNSIGNED | NULL, FK → participants | PARTICIPANT일 때 |
| `curriculum_id` | BIGINT UNSIGNED | NULL, FK → curricula | PLAN일 때 (과외에 연결된 커리큘럼만) |
| `token` | VARCHAR(64) | NOT NULL, UNIQUE | ICS 토큰. URL은 https://{도메인}/cal/{token}.ics, 애플은 webcal:// |
| `active_key` | VARCHAR(40) | 생성 컬럼 | IF(revoked_at IS NULL, CONCAT(owner_type, ‘:’, COALESCE(teacher_id, participant_id, curriculum_id)), NULL) STORED |
| `issued_at` | DATETIME | NOT NULL |  |
| `revoked_at` | DATETIME | NULL | 재발급 · 링크 재발급 · 참여자 삭제 때 폐기 |
| `last_fetched_at` | DATETIME | NULL | 캘린더 앱이 마지막으로 가져간 시각 (운영 확인용) |
- 제약: UNIQUE(active_key) — 주인마다 살아 있는 토큰은 1개. 앱 검증: owner_type에 맞는 FK 하나만 값.
- 피드 범위: 오늘 기준 과거 4주 ~ 미래 8주. 선생님 피드 = 모든 진행 중 과외의 수업 · 휴강(‘[휴강] …’) · 보강(‘[보강] …’) · 시간 변경 + 선생님 일정. 학부모 · 계획서 피드 = 그 과외의 수업 · 휴강 · 보강 · 시간 변경 + 공유한 일정. 금액 · 메모는 넣지 않아요.
- 일정 제목: 선생님 · 학부모 피드가 같아요. 수업은 학생 이름(성 제외) + 과목 (예: ‘서아 영어 수업’), 일정은 ‘종류 · 이름’ (예: ‘학교 시험 · 서아’, 학생 없는 일정은 종류만). 학부모 피드도 QA 기획 요청으로 선생님 피드와 같게 바꿨어요 (#200).
- 과외 종료(7.1.2) 후에는 피드에서 미래 일정을 빼요. 선생님 피드는 종료한 과외를 아예 빼요.
- 구현 메모 (#117, V8): 엔티티 `CalendarSubscription`(active_key는 DB 생성 열이라 매핑하지 않음). TEACHER와 PARTICIPANT(#137, 학부모 링크 `POST /api/v1/links/{token}/calendar-subscription`)를 발급해요. 학부모 피드는 학부모 링크와 같은 기준(`ParticipantLinkService.isOpenParentLink`)으로 닫혀요. curriculum_id는 curricula 테이블이 생기는 PR에서 ALTER로 더해요. 피드는 `GET /cal/{token}.ics`(백엔드 주소 `app.calendar.feed-base-url`), 재발급은 이전 행을 폐기하고 새 행을 만들어요. 탈퇴하면 선생님 구독과 그 과외 학부모 구독을 모두 폐기해요(#174).
- ’PLAN’은 명세 9.2.5 ’수업 계획서 화면에도 [내 캘린더에 추가]’를 위한 가정이에요. 상담 단계(과외 없음)에는 일정이 없어 버튼을 숨겨요.

### parent_requests (학부모 요청)

`P2`

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `id` | BIGINT UNSIGNED | PK |  |
| `tutoring_id` | BIGINT UNSIGNED | FK → tutorings |  |
| `requester_id` | BIGINT UNSIGNED | FK → participants | 요청한 학부모 |
| `request_type` | ENUM(‘ABSENCE’,‘TIME_CHANGE’) | NOT NULL | 결석 / 시간 변경 |
| `target_session_id` | BIGINT UNSIGNED | FK → sessions | 대상 회차 |
| `desired_date` | DATE | NULL |  |
| `desired_start_time / desired_end_time` | TIME | NULL |  |
| `memo` | VARCHAR(200) | NULL |  |
| `status` | ENUM(‘PENDING’,‘APPROVED’,‘REJECTED’,‘COUNTER_PROPOSED’) | NOT NULL |  |
| `makeup_request_id` | BIGINT UNSIGNED | NULL, FK → makeup_requests | 다른 날짜 제안 시 |
| `processed_at` | DATETIME | NULL |  |
| `created_at` | DATETIME | NOT NULL |  |
- P2 (5.3.1). 다른 날짜 제안 대상이 아직 휴강되지 않은 회차라 makeup_requests 대상 컬럼 이름은 도입 때 정해요.

