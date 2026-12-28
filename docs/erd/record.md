# ERD — 기록

> 공통 규칙 · 테이블 목록 · 관계도: [README](./README.md)

## 6. 기록 도메인

회차별 기록 1행과 교재별 진도 행으로 저장해요. 리포트 발송 뒤에 기록을 고치면 기록만 바뀌어요. 원본을 session_record_revisions에 남기는 건 릴리즈 이후예요 (#158).

### session_records (수업 기록)

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `id` | BIGINT UNSIGNED | PK |  |
| `session_id` | BIGINT UNSIGNED | UNIQUE, FK → sessions | 회차 1 : 기록 1 |
| `understanding` | ENUM(‘HIGH’,‘MEDIUM’,‘LOW’) | NOT NULL | 이해도 상 / 중 / 하 (P0 필수) |
| `attitude` | ENUM(‘HIGH’,‘MEDIUM’,‘LOW’) | NULL | 태도 · 집중도. P2 (4.2.5와 함께) |
| `previous_homework_result` | ENUM(‘DONE’,‘PARTIAL’,‘NOT_DONE’) | NULL | 지난 숙제. 첫 회차 · 지난 숙제 없으면 NULL |
| `next_homework` | VARCHAR(100) | NULL | 다음 숙제. 없음이면 NULL |
| `observation_memo` | VARCHAR(100) | NULL | 관찰 한 줄. 선생님만 보는 비공개 값 (근황 카톡 · 근황 링크 · 리포트에 원문을 보내지 않음, #232) |
| `created_at / updated_at` | DATETIME | NOT NULL |  |
- 이해도는 P0 필수, 태도는 P2(4.2.1)라 attitude는 그때까지 쓰지 않아요.
- 중복 저장은 sessions의 UNIQUE(schedule_id, original_date)와 이 테이블의 UNIQUE(session_id)로 막아요. 같은 회차를 두 번 저장하면 409예요.

### session_progress (회차 진도)

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `id` | BIGINT UNSIGNED | PK |  |
| `session_id` | BIGINT UNSIGNED | FK → sessions |  |
| `textbook_id` | BIGINT UNSIGNED | FK → textbooks |  |
| `start_position` | SMALLINT UNSIGNED | NOT NULL | 이번 수업 시작 진도 |
| `end_position` | SMALLINT UNSIGNED | NOT NULL | 이번 수업 끝 진도. 교재의 마지막 진도 = 가장 최근 회차의 이 값 |
- 제약: UNIQUE(session_id, textbook_id).
- 진도는 모든 단위(기타 포함)에서 숫자 범위예요(4.1.2). [안 함]인 교재는 행을 넣지 않아요. 앱 검증: start ≤ end, 회차당 교재 1~5개.

### session_record_revisions (기록 정정)

`릴리즈 이후` (#158, 아직 테이블 없음)

| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| `id` | BIGINT UNSIGNED | PK |  |
| `session_record_id` | BIGINT UNSIGNED | NOT NULL, FK → session_records |  |
| `before_snapshot` | JSON | NOT NULL | 수정 전 기록 + 진도 전체 |
| `created_at` | DATETIME | NOT NULL | 정정 시각 |
- 저장 시점(4.3.2): 소속 사이클의 정산 리포트가 SENT인 기록을 고칠 때만 행을 남겨요. 발송 전이면 그냥 고치고 리포트 통계를 다시 계산해요. 발송 후에는 리포트 · 교육비를 바꾸지 않아요.
- 숙제 수행률 = (DONE + PARTIAL × 0.5) ÷ previous_homework_result IS NOT NULL인 기록 수 × 100.

### 기록 구현 메모 (팀 결정, 위 표보다 우선)

엔티티: `com.sudam.domain.record.entity`의 `SessionRecord` · `SessionProgress`. 저장 API는 `POST /api/v1/tutorings/{tutoringId}/records` (`TutoringRecordService.save`), 기록 화면은 `GET /api/v1/tutorings/{tutoringId}/record-form` (`RecordFormService.getRecordForm`, 이 회차 날짜보다 앞선 기록의 진도 · 숙제를 읽음). 두 API 모두 `sessionId`(저장된 예정 회차) 또는 (`scheduleId`, `originalDate`)(저장 전 정규 회차)로 회차를 가리키고, 회차 · 상태 · 정산 날짜 검사는 `RecordLessonFinder`에서 함께 한다.

- 기록과 진도는 둘 다 회차를 가리키는 단방향 연관관계(`@OneToOne(LAZY)` · `@ManyToOne(LAZY)`)예요. `Session`에는 반대편 매핑을 두지 않아요. 회차 · 기록 · 진도는 서비스가 한 트랜잭션에서 함께 저장해요.
- `attitude` 컬럼은 P2라 두지 않았어요. 진도는 `textbooks.start_position`과 같은 SMALLINT예요.
- 동시 기록 요청은 고려하지 않아요(비관적 락 미도입). 같은 회차를 동시에 저장하면 늦은 요청은 유니크 제약에 걸려 500이에요.
- 저장된 예정 회차(보강 · 시간 변경)를 기록하면 새 회차 행 없이 그 행을 `Session.complete`로 COMPLETED · 인정 회차 · 진행 중 사이클로 바꾸고, 기록 · 진도 행은 그 회차를 가리켜요.
- 정산된 날짜(마지막 정산 사이클의 마지막 인정 날짜 이하)의 기록은 `RECORD409_4`로 거부해요 (#63, 휴강과 같은 기준).
- 기록 수정(#95): `PUT /api/v1/sessions/{sessionId}/record` (`TutoringRecordService.update`). 기록 행은 `SessionRecord.update`로 바꾸고, 진도는 `UNIQUE(session_id, textbook_id)` 때문에 벌크 DELETE(`deleteAllBySessionId`)로 먼저 지운 뒤 다시 저장해요 (Hibernate가 flush 때 INSERT를 DELETE보다 먼저 보내요).
    - 진도만 고치면 기록 행에 바뀐 값이 없어 `updated_at`이 그대로라, 수정 때마다 `touchUpdatedAt`으로 갱신해요. 정산 리포트의 '기록이 바뀌었어요'가 이 값을 비교해요.
    - 소속 사이클의 리포트가 발송 전이면 리포트를 다시 계산하고 코멘트 확인을 해제해요. 발송했으면 기록만 바꿔요 (`docs/erd/settlement.md` 정산 리포트 구현 메모).
    - 기록 화면은 `RecordLessonFinder.findForForm`이 `sessionId`로 연 기록한 회차를 기록 가능 검사(이미 기록 · 정산된 날짜) 없이 돌려줘 수정 모드로 열어요.
- 아직 넣지 않은 규칙: 종료된 과외 · 사용 종료 교재의 기록 거부.

