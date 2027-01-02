# API — 과외

> 공통 규칙 · 응답 형식 · 성공/에러 코드: [README](./README.md)

## 과외

### 과외 만들기 — `POST /api/v1/tutorings` (`201`, `TUTORING201_1`)

선생님이 학생 · 교재 · 일정 · 정산 · 계좌 · 알림 · 초대 정보를 한 번에 보내 과외를 만든다. 과외 · 일정 · 교재 · 정산 정책 · 알림 설정 · 사이클 1 · 참여자 · (선불이면) 첫 청구를 **한 트랜잭션**으로 만들고, 실패하면 전부 롤백한다. 요청 헤더 `Idempotency-Key`(UUID)가 **필수**다 (공통 '멱등 키' 절 참고). **구독 검사 (1.2.2):** 수업 중 과외(삭제 안 됨)가 1개 이상이면 구독이 이용 중 · 유예여야 한다. 아니면 구독 결제가 승인 대기일 때 `TUTORING402_2`(토스트 '구독 입금을 확인하고 있어요'), 그 외 `TUTORING402_1`(T-33 구독 시트 → 아래 '과외 임시 저장'). 프로필 잠금 안에서 세므로 동시에 두 과외를 보내도 둘 다 통과하지 않는다.

| 요청 필드 | 필수 | 제약 |
| --- | --- | --- |
| `preset.skipped` | O | boolean. `true`면 운영 방식 답을 무시한다 |
| `preset.parentUpdateAnswer` | 조건 | `EVERY_SESSION` / `AT_SETTLEMENT` / `NONE`. `skipped`가 `false`면 필수 |
| `student.name` | O | 1~10자. 이모지 불가 (#230) |
| `student.gradeLevel` | O | 0~12 (0 = 기타) |
| `student.gradeOther` | 조건 | 10자 이내. `gradeLevel`이 0이면 공백 아닌 값 필수, 아니면 저장하지 않는다 |
| `student.subjects[]` | O | 1개 이상, `ENGLISH` / `MATH` / `KOREAN` / `SCIENCE` / `SOCIAL` / `OTHER`, 중복 불가 |
| `student.subjectOther` | 조건 | 10자 이내. `subjects`에 `OTHER`가 있으면 공백 아닌 값 필수, 아니면 저장하지 않는다 |
| `textbooks[]` | O | 1~5권 |
| `textbooks[].name` / `progressUnit` | O | 1~20자 / `ProgressUnit` enum |
| `textbooks[].customUnitLabel` | 조건 | 5자 이내. `progressUnit`이 `CUSTOM`이면 공백 아닌 값 필수, 아니면 저장하지 않는다 |
| `textbooks[].startPosition` | X | 0 이상. 없으면 0 |
| `schedules[]` | O | 1개 이상. `dayOfWeek` 중복 불가 |
| `schedules[].dayOfWeek` | O | 1(월)~7(일) |
| `schedules[].startTime` / `endTime` | O | `HH:mm`(초를 붙이면 `COMMON400`), 10분 단위, 시작 < 종료 |
| `policy.settlementSessionCount` | O | 1~20 |
| `policy.paymentTiming` | O | `PREPAID`(선불) / `POSTPAID`(후불) |
| `policy.tuitionFee` | O | 10,000~10,000,000 (원) |
| `account.bankCode` | X | 숫자 3자리. 은행 목록(`GET /api/v1/banks`)의 `code`. '기타' 직접 입력이면 보내지 않는다 |
| `account.bankName` | O | 1~20자 |
| `account.accountNumber` | O | 숫자와 하이픈만, 숫자 10~14자리 |
| `account.accountHolder` | O | 1~20자. 이모지 불가 (#230) |
| `settings.parentUpdateFrequency` | O | `EVERY_SESSION` / `AT_SETTLEMENT` / `NONE` |
| `settings.homeworkNotifyEnabled` | O | boolean |
| `settings.unpaidReminderEnabled` | X | boolean. 없으면 `false` |
| `invite.parents[]` | O | 1~2명 |
| `invite.parents[].phone` | O | `010-?####-?####` (하이픈은 지우고 저장) |
| `invite.parents[].label` | X | `MOTHER` / `FATHER` / `GUARDIAN`. 없으면 `GUARDIAN` |
| `invite.studentPhone` | X | 학부모 번호와 같은 형식 |
| `draftId` | X | [이어서 만들기]일 때 저장해 둔 과외 ID. 내 저장본(SAVED)이 아니면 `TUTORING404_3`. 과외가 만들어지면 저장본은 사용됨 |
| `curriculumId` | X | [이 커리큘럼으로 과외 만들기](11.4.3)에서 왔으면 그 커리큘럼. 저장하면 커리큘럼 · 상담 학생에 과외가 연결된다 ([curriculum.md](./curriculum.md)) |
| `consultStudentId` | X | 받지 않는다(커리큘럼에서 꺼냄). 값이 오면 `TUTORING400_4` |

```json
{
  "preset": { "skipped": false, "parentUpdateAnswer": "EVERY_SESSION" },
  "student": { "name": "윤서아", "gradeLevel": 8, "gradeOther": null, "subjects": ["ENGLISH"], "subjectOther": null },
  "textbooks": [ { "name": "수능특강 영어", "progressUnit": "CUSTOM", "customUnitLabel": "강", "startPosition": 0 } ],
  "schedules": [ { "dayOfWeek": 3, "startTime": "18:00", "endTime": "19:30" } ],
  "policy": { "settlementSessionCount": 8, "paymentTiming": "PREPAID", "tuitionFee": 400000 },
  "account": { "bankCode": "090", "bankName": "카카오뱅크", "accountNumber": "3333-01-1234567", "accountHolder": "한서윤" },
  "settings": { "parentUpdateFrequency": "EVERY_SESSION", "homeworkNotifyEnabled": true, "unpaidReminderEnabled": true },
  "invite": { "parents": [ { "phone": "010-1234-5678", "label": "MOTHER" } ], "studentPhone": "010-2345-6789" }
}
```

- 검증은 두 단계다. **필드 규칙**(필수 · 길이 · 범위 · 형식, 학부모 3명 이상 포함)은 `COMMON400`이고 `result`에 필드별 메시지가 담긴다. **필드를 넘나드는 규칙**(기타 칸 · 운영 방식 답 · 요일 중복 · 수업 시간 · 번호 중복 · 미룬 필드)은 `TUTORING400_1`~`5`다. 저장 전에 모두 검사한다.
- 학부모 3명 이상은 Notion의 409가 아니라 입력 규칙 위반이라 `COMMON400`이다.
- 학생 번호(`invite.studentPhone`)가 없으면 학생 참여자를 만들지 않고, `homeworkNotifyEnabled`는 보낼 곳이 없어 `false`로 저장한다.
- 은행: `bankCode`가 있으면 그 코드가 기준이고, `bank_name`은 목록 이름으로 저장한다(보낸 `bankName`은 쓰지 않는다). 목록에 없는 코드면 `TUTORING400_6`.
- `bankCode`가 없으면(이전 앱 · '기타' 직접 입력) 은행 이름에서 괄호 표기(`iM뱅크(대구)`의 `(대구)`) · 모든 공백 · 끝의 '은행'을 지운 뒤 지원 은행 24곳과 맞춰 `bankCode`를 저장한다. 이름은 입력값 그대로 둔다. 목록에 없으면 `bankCode`는 `null`.
- 기존 수업과 시간 겹침: 같은 선생님의 수업 중(`ACTIVE`, 삭제 안 됨) 과외에서 오늘 적용 중인 일정과 **같은 요일에 시간이 겹치면** `TUTORING409_4`. 끝과 시작이 맞닿는 것(18:30 끝 → 18:30 시작)은 허용한다. 프로필 잠금 안에서 보므로 겹치는 두 과외를 동시에 보내도 둘 다 통과하지 않는다. 구독 검사(402)보다 먼저 본다. 과외 임시 저장은 검사하지 않고 [이어서 만들기]의 이 API에서 걸린다.
- `presetType` 판정: `skipped`면 `SIMPLE`, 아니면 `parentUpdateAnswer`로만 정한다 (`EVERY_SESSION` → `THOROUGH`, `AT_SETTLEMENT` → `SIMPLE`, `NONE` → `MINIMAL`). 숙제 알림은 영향을 주지 않는다.

응답 (`201`):

```json
{
  "tutoringId": 12,
  "cycleId": 34,
  "presetType": "THOROUGH",
  "isFirstTutoring": true,
  "firstLesson": { "date": "2026-12-02", "dayOfWeek": 3, "startTime": "18:00" },
  "participants": [
    { "participantId": 51, "role": "PARENT", "label": "MOTHER", "linkUrl": "https://sudam.app/l/..." },
    { "participantId": 52, "role": "STUDENT", "label": null, "linkUrl": "https://sudam.app/s/..." }
  ],
  "hasPlan": false,
  "firstInvoice": {
    "invoiceId": 77, "invoiceName": "첫 8회차", "amount": 400000,
    "bankCode": "090", "bankName": "카카오뱅크", "accountLast4": "4567", "accountHolder": "한서윤"
  },
  "studentInviteQueued": true
}
```

- `isFirstTutoring`: 이 선생님의 첫 과외면 `true` (`teacher_profiles.first_tutoring_created_at`을 처음 기록할 때).
- `firstLesson`: 오늘을 포함해 가장 빠른 회차. 오늘 수업이 이미 지난 시간이어도 오늘로 돌려준다. `dayOfWeek`는 1(월)~7(일).
- `participants[]`: 학부모(`PARENT`)를 요청 순서대로, 학생(`STUDENT`)은 번호가 있을 때만 마지막에. 학생의 `label`은 `null`. `linkUrl`은 참여자별 초대 링크. 학부모는 `/l/{token}`, 학생은 학생 링크 `/s/{token}`(#167).
- `firstInvoice`: **선불만** 발행하고 후불이면 `null`. `invoiceName`은 `첫 {settlementSessionCount}회차`. 계좌는 `bankCode` · `bankName` · `accountLast4` · `accountHolder`로 나눠 준다 (전체 번호는 내려주지 않는다). 선불이면 카톡을 받을 수 있는 학부모마다 첫 교육비 안내(`FIRST_INVOICE`) '발송 전' 기록을 함께 만든다. 첫 교육비 안내 창을 닫아도 홈 '안 보낸 카톡'에서 다시 보낼 수 있다 (3차 QA, #246).
- `hasPlan`: 커리큘럼(`curriculumId`)으로 만들었으면 `true`. 초대 요약의 '함께 보내요 · 수업 계획서' 표시에 쓴다(계획서 링크 자체는 다음 작업).
- `studentInviteQueued`: 학생 번호를 넣어 학생 참여자(학생 초대 링크)를 만들었고 학생이 중3 이상이면 `true`, 아니면 `false`. `true`면 프론트가 학생 초대 카톡(`POST /shares`, `INVITE`, 학생 `participantId`)을 이어서 보낸다 (#167). 초1~중2 · 학년 기타 학생은 보호자 동의 전이라 초대를 보내지 않아(`SHARE409_6`) 참여자 · 링크는 만들지만 `false`다. 학부모가 L-07에서 숙제 알림에 동의하면 바로 초대 수락이 되고, 그 뒤로는 학생 링크를 보낼 수 있다.
- `curriculumId`로 만들 때 커리큘럼 쪽 실패는 저장 전에 난다: 없음 · 남의 것 · 생성 전 `CURRICULUM404_1`, 이미 과외로 만듦 `CURRICULUM409_3`, 생성 중 `CURRICULUM409_1`, 이미 과외 중인 학생용 `CURRICULUM409_5`. 구독 검사(402)가 먼저다.

| 상황 | HTTP | code |
| --- | --- | --- |
| 헤더 `Idempotency-Key` 없음 · UUID 아님 / 처리 중 / 같은 키 · 다른 요청 | 400 / 409 / 422 | `IDEMPOTENCY400_1` / `IDEMPOTENCY409_1` / `IDEMPOTENCY422_1` |
| 필드 검증 실패 (`result`에 필드별 메시지, 학부모 3명 이상 포함) / 날짜 · 시간 · enum 형식 오류 (`result: null`) | 400 | `COMMON400` |
| 같은 요일 일정 두 번 | 400 | `TUTORING400_1` |
| 시작 ≥ 종료 · 10분 단위 아님 | 400 | `TUTORING400_2` |
| 같은 번호 두 번 (학부모끼리 · 학부모와 학생, 하이픈을 지운 뒤 비교) | 400 | `TUTORING400_3` |
| `consultStudentId`가 `null`이 아님 | 400 | `TUTORING400_4` |
| 기타 칸 누락 (`gradeOther` · `subjectOther` · `customUnitLabel`) / `subjects` 중복 / `skipped=false`인데 `parentUpdateAnswer` 없음 | 400 | `TUTORING400_5` |
| `account.bankCode`가 은행 목록에 없음 (형식 오류는 `COMMON400`) | 400 | `TUTORING400_6` |
| 수업 중 과외가 있고 구독이 이용 중 · 유예가 아님 / 구독 결제 승인 대기 | 402 | `TUTORING402_1` / `TUTORING402_2` |
| 선생님 프로필 없음 (등록 전) | 404 | `TUTORING404_1` |
| `draftId`가 내 저장본이 아니거나 이미 사용함 | 404 | `TUTORING404_3` |
| 같은 요일에 수업 중 과외와 시간이 겹침 (맞닿음은 허용) | 409 | `TUTORING409_4` |

Notion 에러 이름 → 저장소 코드 (D9). 저장소는 코드 규칙(도메인 + 상태 + 순번)을 따르고, 이름은 `TutoringErrorCode` 상수명이다.

| Notion 이름 | 저장소 코드 | 비고 |
| --- | --- | --- |
| `SCHEDULE_DUPLICATE_DAY` | `TUTORING400_1` | |
| `INVALID_LESSON_TIME` | `TUTORING400_2` | |
| `DUPLICATE_PHONE` | `TUTORING400_3` | |
| `UNSUPPORTED_FIELD` | `TUTORING400_4` | |
| `INVALID_INPUT` | `TUTORING400_5` | |
| `TEACHER_PROFILE_NOT_FOUND` | `TUTORING404_1` | |
| (없음) | `TUTORING400_6` | Notion 명세 이후 추가 (`account.bankCode`) |
| 학부모 초과 (409) | `COMMON400` | 409가 아니라 입력 규칙 위반 400 |
| `CYCLE409_2` | (없음) | 새 과외라 발생하지 않는다. 생기면 버그 |

### 지난 과외 계좌 — `GET /api/v1/tutorings/last-account` (`200`, `TUTORING200_1`)

과외 만들기 4/5(정산 · 계좌)를 지난 과외 계좌로 미리 채울 때 부른다. 요청 파라미터는 없다. 응답 `account`는 과외 만들기 요청의 `account`에 **그대로 다시 보낼 수 있는 형태**다.

```json
{ "account": { "bankCode": "004", "bankName": "국민", "accountNumber": "12345601401492", "accountHolder": "한서윤", "fromTutoringId": 31 } }
```

- 어느 계좌인가: 선생님의 과외 중 **삭제되지 않은 것**(진행 · 종료 모두) 가운데 가장 최근에 만든 과외(id 최대)의, 적용 회차가 가장 큰 정책 계좌. 다른 선생님의 과외는 보지 않는다.
- 과외가 없으면 `{ "account": null }` (키는 남는다).
- `bankName`: 저장된 `bank_code`가 은행 목록에 있으면 목록 이름(예: 저장값 `국민은행` · `004` → `국민`), 없으면 저장된 이름 그대로. 다시 보내면 같은 `bank_code`로 저장된다.
- `bankCode`: 저장된 은행 코드. '기타' 은행이면 `null`.
- `accountNumber`: 복호화한 계좌번호 전체(숫자만). 선생님 본인 요청에만 내려주며 서버 로그에 남기지 않는다.
- 에러: 인증 실패 401(공통)만 있다.
- Notion 명세와 다른 점: 성공 코드 `TUTORING200_3` → `TUTORING200_1`(코드 규칙의 첫 200), 삭제된 과외 제외, `bankName` 목록 이름으로 정규화.

### 은행 목록 — `GET /api/v1/banks` (`200`, `TUTORING200_3`)

과외 만들기 4/5 은행 선택 시트(T-07)에 보여 줄 지원 은행 목록. 요청 파라미터는 없다. 은행 목록의 기준은 서버(`Bank` enum)이고, 은행 추가 · 이름 변경은 앱 업데이트 없이 서버 배포로 반영된다.

```json
{ "banks": [ { "code": "004", "name": "국민" }, { "code": "088", "name": "신한" }, { "code": "020", "name": "우리" } ] }
```

- 24곳을 화면 순서대로 준다 (위 예시는 앞 3곳만). 목록은 `docs/erd/tutoring.md`의 은행 목록(2.2.4)과 같다.
- `code`: 금융결제원 은행 코드. 과외 만들기 `account.bankCode`에 그대로 보낸다. 프론트는 `code`로 로고를 찾는다.
- '기타'(직접 입력)는 목록에 없다. 프론트가 목록 끝에 붙이고, 고르면 `bankCode` 없이 `bankName`만 보낸다.
- 에러: 인증 실패 401(공통)만 있다.

### 학생 목록 — `GET /api/v1/tutorings?status=` (`200`, `TUTORING200_2`)

학생 탭 '수업 중 N' 카드 목록 (HI-FI 3-1차 T-16). 카드: '윤서아 고1 · 영어' / '월 · 수 · 금 18:00' / '7/8회차' / '수신 동의함' 태그. '수업 중 N'은 `activeCount`.
같은 화면 위쪽의 '승인 대기' · '승인 완료' 카드(저장해 둔 과외)는 이 API가 아니라 `GET /api/v1/tutoring-drafts/current` 몫이다 (아래 '과외 임시 저장').

| Query | 필수 | 설명 |
| --- | --- | --- |
| `status` | X | `ACTIVE`(기본) · `ENDED`('종료' 목록) · `ALL`. 대소문자를 구분하며 그 외 값은 `400 COMMON400` + `result.status` |

```json
{
  "activeCount": 2,
  "items": [
    {
      "tutoringId": 31, "studentName": "윤서아", "subjectName": "영어",
      "gradeLevel": 10, "gradeLabel": "고1", "status": "ACTIVE",
      "schedules": [ { "dayOfWeek": 1, "startTime": "18:00", "endTime": "19:30" } ],
      "cycle": { "cycleNo": 1, "recognizedCount": 7, "settlementSessionCount": 8 },
      "parentStatus": "ACCEPTED"
    }
  ]
}
```

| 필드 | 타입 | 설명 |
| --- | --- | --- |
| `activeCount` | Long | 수업 중 과외 수. `status`와 상관없다 ([+ 과외 만들기] 시트 문구 · 구독 판단) |
| `items[].tutoringId` | Long | 정렬: 오름차순 (달력 학생 색 순서와 같음) |
| `items[].studentName` | String | |
| `items[].subjectName` | String | 과목을 ' · '로 이은 이름 (예: `영어 · 수학`), 기타는 직접 입력값 |
| `items[].gradeLevel` | Integer | 오늘 기준 학년 = 저장 학년 + (올해 학년도 − 저장 학년도). 학년도는 3월 시작. 0 = 기타, 13 이상 = 고3을 넘김 |
| `items[].gradeLabel` | String | `초1`~`초6` · `중1`~`중3` · `고1`~`고3`, 13 이상은 `졸업`, 기타는 직접 입력값 |
| `items[].status` | String | `ACTIVE` / `ENDED` |
| `items[].schedules[]` | Array | **오늘 적용 중인** 반복 일정 (`dayOfWeek` 1=월~7=일, `startTime` · `endTime` HH:mm). 요일 → 시작 시각 순 |
| `items[].cycle` | Object | 진행 중 사이클의 `cycleNo` · `recognizedCount`(인정 회차) · `settlementSessionCount`(정산 회차). `GET /schedules/daily`와 같은 계산 |
| `items[].parentStatus` | String | 삭제되지 않은 학부모 중 한 명이라도 수신 동의(`AGREED`)면 `ACCEPTED`('수신 동의'), 아니면 `PENDING`('동의 대기') |

- 대상: 선생님 본인의 **삭제되지 않은** 과외. 과외가 없으면 `items: []` (프론트는 [과외 만들기] 버튼 표시).
- 종료 과외도 같은 모양으로 내려준다. 진행 중 사이클이 없으므로 `cycle`은 마지막 사이클 다음 번호 · 인정 0이다 ('종료' 목록 화면은 이름 + '수업 종료'만 쓴다).
- 페이징 없음: 선생님당 과외 수가 작고 카드 전부를 한 화면에 보여 준다. 쿼리 수는 과외 수와 상관없이 고정이다 (일정 · 사이클 · 학부모를 과외 id IN으로 묶어 조회).
- 참여자별 상태(receiveStatus)는 학생 상세 `GET /tutorings/{id}`에만 있다.
- 에러: 잘못된 `status` 400, 인증 실패 401(공통).
- Notion 명세와 다른 점: 성공 코드 `TUTORING200_1` → `TUTORING200_2`(200_1은 지난 과외 계좌가 사용), `gradeLabel` '졸업' 규칙 추가, 종료 과외 `cycle` 규칙 명시.

### 학생 상세 — `GET /api/v1/tutorings/{tutoringId}` (`200`, `TUTORING200_5`)

학생 탭 카드를 눌러 여는 T-17 학생 상세. 카드 순서(정산 조건 → 변경 이력 → 교재 → 커리큘럼 → 공유 설정 → 받는 사람 → 일정)대로 한 번에 내려준다. 맨 아래 [수업 종료] 시트 금액(`endPreview`)도 담는다.

```json
{
  "tutoringId": 31, "status": "ACTIVE", "endedAt": null,
  "student": { "name": "윤서아", "gradeLevel": 10, "gradeLabel": "고1", "gradeOther": null, "subjectName": "영어", "needsGuardianConsent": false },
  "cycle": { "cycleNo": 2, "recognizedCount": 5, "settlementSessionCount": 8 },
  "currentPolicy": {
    "policyId": 77, "settlementSessionCount": 8, "paymentTiming": "PREPAID", "tuitionFee": 360000, "unitPrice": 45000,
    "sameDayCancelRecognized": false,
    "account": { "bankCode": "004", "bankName": "국민", "accountNumber": "12345678901492", "accountHolder": "한서윤" }
  },
  "scheduledPolicy": { "policyId": 90, "effectiveCycleNo": 3, "effectiveFromDate": "2026-12-21", "tuitionFee": 380000, "unitPrice": 47500 },
  "policyHistory": [
    { "policyId": 90, "effectiveCycleNo": 3, "effectiveFromDate": "2026-12-21", "settlementSessionCount": 8, "paymentTiming": "PREPAID", "tuitionFee": 380000, "scheduled": true },
    { "policyId": 77, "effectiveCycleNo": 1, "effectiveFromDate": "2026-09-01", "settlementSessionCount": 8, "paymentTiming": "PREPAID", "tuitionFee": 360000, "scheduled": false }
  ],
  "textbooks": [ { "textbookId": 210, "name": "수능특강 영어", "progressUnit": "CUSTOM", "customUnitLabel": "강", "lastPosition": 6, "ended": false } ],
  "curriculum": { "curriculumId": 30, "goalLine": "중위권 → 12월 기말고사 내신 대비", "periodLabel": "3개월", "frequencyLabel": "주 2회", "linked": true },
  "curriculumDraft": null,
  "settings": { "parentUpdateFrequency": "EVERY_SESSION", "homeworkNotifyEnabled": true, "unpaidReminderEnabled": false, "presetType": "THOROUGH" },
  "receivers": [
    { "participantId": 140, "role": "PARENT", "label": "MOTHER", "receiveStatus": "LINK" },
    { "participantId": 141, "role": "STUDENT", "label": null, "receiveStatus": "INVITE_PENDING" }
  ],
  "schedules": [ { "scheduleId": 7, "dayOfWeek": 1, "startTime": "18:00", "endTime": "19:30" } ],
  "upcoming": {
    "nextLesson": { "date": "2026-12-16", "startTime": "18:00", "endTime": "19:30", "sessionType": "REGULAR", "timeChanged": false },
    "makeup": { "makeupRequestId": 501, "status": "SELECTED", "selectedDate": "2026-12-18", "selectedStartTime": "20:00", "isCandidatesShared": true }
  },
  "endPreview": { "recognizedCount": 6, "settlementSessionCount": 8, "unitPrice": 45000, "paymentTiming": "PREPAID", "finalAmount": 360000, "refundableAmount": 90000, "prepaidPaid": true }
}
```

| 필드 | 타입 | 설명 |
| --- | --- | --- |
| `endedAt` | String | 수업 종료 시각. 수업 중이면 `null` |
| `student` | Object | 학년 · 과목 규칙은 학생 목록과 같다. `needsGuardianConsent`: 현재 학년 초1~중2(1~8)이거나 학년 기타면 true (학생 숙제 알림에 보호자 동의 필요) |
| `cycle` | Object | 학생 목록 `items[].cycle`과 같은 값 |
| `currentPolicy` | Object | **진행 중 사이클에 적용되는** 정책 ('8회차 · 선불', '360,000원 · 회당 45,000원', 학생 당일 취소 인정 여부). `unitPrice` = 수업료 ÷ 정산 회차(원 미만 버림) |
| `currentPolicy.account` | Object | 선생님 본인 계좌라 **전체 번호**(숫자만). `bankName`은 은행 목록에 있으면 목록 표시 이름, '기타' 은행이면 입력값(`bankCode` null) |
| `textbooks[]` | Array | 등록 순. `lastPosition`: 오늘까지 기록한 마지막 진도, 기록이 없으면 시작 진도. `ended`: 사용 종료 |
| `curriculum` | object | 커리큘럼 카드(7.2.3, T-17 '목표 · 기간 · 커리큘럼 보기'). 커리큘럼으로 만들었거나 연결했으면 `linked: true`, 이 과외용으로 받았지만 아직 연결 전이면 `linked: false`(학부모에게 보이지 않음), 없으면 `null`. [커리큘럼 보기]는 `GET /api/v1/curricula/{curriculumId}` |
| `curriculumDraft` | object | 이 과외용 학생 정보만 저장하고 커리큘럼은 아직 없을 때(입금 확인 중) `{ "consultStudentId": 12 }`. [학생 정보로 커리큘럼 받기]를 누르면 빈 화면 대신 이 상담 학생을 연다. 커리큘럼이 있거나 끝난 과외면 `null` |
| `settings` | Object | 공유 설정 카드 (근황 빈도 · 학생 숙제 알림 · 미입금 알림 · 기록 방식) |
| `receivers[]` | Array | 삭제되지 않은 학부모 · 학생. 학부모 먼저, 같은 역할은 등록 순. 번호 · 링크는 화면에 없어 담지 않는다 ([초대 링크 다시 보내기]는 `POST /shares`). 학생은 번호를 넣고 만든 과외에만 있다. **STUDENT 행이 없으면 프론트가 '학생 · 초대 안 함'을 그린다** |
| `schedules[]` | Array | 오늘 적용 중인 반복 일정. 요일 → 시작 시각 순 |
| `upcoming` | Object | 일정 카드. **수업 중이고 수신 동의(AGREED)한 학부모가 있을 때만**, 아니면 `null` |
| `upcoming.nextLesson` | Object | 8주 안에서 지금 이후 첫 회차 (휴강 · 오늘 이미 시작한 수업 제외). 없으면 `null`. `timeChanged`는 시간 변경 기능 전까지 항상 false |
| `upcoming.makeup` | Object | 가장 최근의 진행 중 보강 요청. `isCandidatesShared`는 지금 후보를 보강 카톡으로 보냈는지(공유 창을 닫았으면 `false`). `SENT`('학부모 선택 대기') · `OTHER_DATE_REQUESTED`는 날짜가 `null`, `SELECTED`는 확정된 보강 날짜 · 시각. 진행 중으로 보지 않는 것: 후보 날짜가 모두 지난 `SENT`(학부모 화면도 '후보날짜 만료'), 확정 보강 날짜가 오늘보다 앞이거나(날짜 기준) 이미 기록 · 휴강된 `SELECTED`. 없으면 `null` |

`receiveStatus` (위에서부터 먼저 맞는 것)

| 값 | 화면 문구 | 조건 |
| --- | --- | --- |
| `LINK_REVOKED` | 링크 끔 | 선생님이 링크를 껐다 (`link_token = NULL`, 아래 '받는 사람 링크 끄기'). '받는 사람 링크 다시 발급'으로 되살린다 |
| `NOT_RECEIVING` | 받지 않음 | `receive_method = NONE` |
| `APP` | 앱으로 보는 중 | `receive_method = APP` (P1) |
| `GUARDIAN_CONSENT_PENDING` | 학부모 동의 대기 | 학생이고 `needsGuardianConsent`이고 보호자 동의(`guardian_consent_at`) 없음 |
| `CONSENT_REJECTED` | 수신 거부 | `notification_consent = REJECTED` |
| `INVITE_PENDING` | 초대 수락 대기 | `notification_consent = PENDING` |
| `LINK` | 링크로 보는 중 | 나머지 (`AGREED`) |

| 상황 | HTTP | code |
| --- | --- | --- |
| `tutoringId`가 숫자가 아님 | 400 | `COMMON400` |
| 인증 실패 | 401 | (공통) |
| 과외가 없음 · 삭제됨 · 다른 선생님 과외 | 404 | `TUTORING404_2` |

- Notion 명세와 다른 점 (Hi-fi T-17 기준):
  - 계좌는 `accountDisplay`(끝 4자리) 대신 분리 필드 · 전체 번호 (T-17이 전체 번호를 보여 줌).
  - `receivers`에 `phone` · `linkUrl` 없음 (T-17에 없음).
  - 과목은 `subjectId` 대신 `subjectName` (과목 복수).
  - '초대 안 함'은 `receiveStatus` 값으로 내려 주지 않는다. 번호 없이 만든 과외는 학생 행이 없고 프론트가 그린다.
  - 성공 코드 `TUTORING200_2` → `TUTORING200_5`, 404 `TUTORING404_1` → `TUTORING404_2` (기존 코드와 겹침).
  - `nextCycleStartDate`는 따로 두지 않고 `scheduledPolicy.effectiveFromDate`에 담는다.
- `scheduledPolicy`: 다음 사이클부터 적용될 수업료('OOO원 적용 예정' 배지). 없으면 `null`이다. `effectiveFromDate`는 다음 사이클 첫 수업 예상일(일정 탭과 같은 예측)이고 모르면 `null`이다.
- `policyHistory`: 정산 조건 변경 이력, 최신순이다. 사이클마다 실제로 적용되는 줄만 담는다.
  - 적용된 줄의 `effectiveFromDate`는 그 사이클 시작일이다. 1번 사이클 줄이 '첫 사이클부터'다.
  - 예정 줄은 `scheduled: true`이고, 문구는 'O월 O일 사이클부터 · OOO원 적용 예정'이다.
  - 1줄뿐이면 변경한 적이 없는 것이므로 화면은 이력 칸을 숨긴다.
- `endPreview`: [수업 종료] 시트 문구. 수업 중일 때만 있고, 종료 API와 같은 계산이다(프론트가 따로 계산하지 않음).
  - 후불: '인정 {recognizedCount}회 × 회당 {unitPrice}원 = {finalAmount}원을 마지막 교육비로 안내해요.'
  - 선불 · 입금함(`prepaidPaid`): '선불로 받은 {settlementSessionCount}회 중 {recognizedCount}회를 진행했어요. 남은 k회 × 회당 {unitPrice}원 = {refundableAmount}원은 앱 밖에서 직접 돌려 드려요.' `refundableAmount`가 0이면 환불 줄을 뺀다.
  - 선불 · 입금 전(또는 진행분보다 덜 받음): 청구액이 {finalAmount}원(진행한 회차분)으로 바뀐다. 돌려 드릴 금액은 없다.
  - 일부만 받았으면 `refundableAmount`가 '남은 k회 × 단가'보다 작을 수 있다(받은 돈 − 진행분). 화면은 이 값을 그대로 보여 준다.
  - `recognizedCount`가 0이면 버튼 하나 [수업 종료]다(정산 · 리포트 없음).


### 수업료 바꾸기 — `POST /api/v1/tutorings/{tutoringId}/policies` (`201`, `TUTORING201_3`)

학생 상세 [정산 조건 바꾸기] → '수업료를 바꿀까요?' 시트의 [다음 사이클부터 적용](2.5.1). **지금 사이클 정산은 그대로**이고, 다음 사이클(진행 중 + 1)부터 새 금액이 적용된다. 정산 회차 · 선불/후불 · 당일 취소 규칙 · 계좌 변경은 P1이다.

```json
{ "tuitionFee": 380000 }
```

```json
{ "policyId": 90, "effectiveCycleNo": 3, "effectiveFromDate": "2026-12-21", "tuitionFee": 380000, "previousTuitionFee": 360000, "unitPrice": 47500, "overwritten": false }
```

- 진행 중 정책을 계좌까지 그대로 복사하고 수업료만 바꾼 정책 이력 행을 만든다(`effective_cycle_no = 진행 중 + 1`).
- **다음 사이클이 시작되기 전에 다시 바꾸면 그 예정 행의 수업료만 덮어쓰고**(이력 1줄), `overwritten: true`를 준다.
- 선불의 다음 사이클 청구는 정산 때 새 사이클 정책으로 만들어지므로 자동으로 새 금액이 된다. 이미 만든 청구는 바꾸지 않는다.
- 응답은 학생 상세 `scheduledPolicy` · `policyHistory` 예정 줄과 같은 값이다. 토스트는 '다음 사이클부터 적용돼요 · 이번 정산은 그대로'다.
- 정산 실행과 같은 과외 행 잠금으로 순서를 맞춘다. `Idempotency-Key`는 선택이다(보내면 24시간 같은 응답).

| 상황 | HTTP | code |
| --- | --- | --- |
| `tuitionFee` 없음 · 10,000 미만 · 10,000,000 초과 | 400 | `COMMON400` |
| 지금 사이클 수업료와 같음 | 400 | `TUTORING400_7` |
| 과외 없음 · 남의 과외 · 삭제됨 | 404 | `TUTORING404_2` |
| 종료한 과외 | 409 | `TUTORING409_2` |

### 공유 설정 바꾸기 — `PATCH /api/v1/tutorings/{tutoringId}/settings` (`200`, `TUTORING200_7`)

학생 상세 공유 설정 카드(7.2.2). **보낸 키만** 바꾼다. 근황 빈도는 다음 기록부터, 숙제 · 미입금 알림은 바로 적용된다.

```json
{ "parentUpdateFrequency": "AT_SETTLEMENT", "homeworkNotifyEnabled": true, "unpaidReminderEnabled": true }
```

| 필드 | 설명 |
| --- | --- |
| `parentUpdateFrequency` | `EVERY_SESSION` 매 수업 후 · `AT_SETTLEMENT` 정산 때만 · `NONE` 보내지 않음 |
| `homeworkNotifyEnabled` | 학생 숙제 알림. 학생 번호가 없으면 켤 수 없다('학생 초대 전') |
| `unpaidReminderEnabled` | 미입금 알림 (전날 9시, 선생님께) |

응답은 `{ parentUpdateFrequency, homeworkNotifyEnabled, unpaidReminderEnabled, presetType, updatedAt }`이다. `presetType`은 처음 판정한 값 그대로이고, 설정을 바꿔도 다시 판정하지 않는다.

| 상황 | HTTP | code |
| --- | --- | --- |
| 키를 하나도 안 보냄(`result.anyField`) · 잘못된 값 | 400 | `COMMON400` |
| 학생 번호 없이 숙제 알림 켬 | 400 | `TUTORING400_8` |
| 과외 없음 · 남의 과외 · 삭제됨 | 404 | `TUTORING404_2` |
| 종료한 과외 | 409 | `TUTORING409_2` |

### 교재 추가 — `POST /api/v1/tutorings/{tutoringId}/textbooks` (`201`, `TUTORING201_4`)

과외를 만든 뒤 교재를 한 권 추가한다 (과외당 5권까지). 본문 · 검증은 과외 만들기의 `textbooks[]` 항목과 같다.

```json
{ "name": "리딩튜터", "progressUnit": "UNIT", "customUnitLabel": null, "startPosition": 0 }
```

응답은 `{ textbookId }`이다. 이름 앞뒤 공백은 지운다. 기록 화면 · 학생 상세 교재 목록에 바로 나온다.

| 상황 | HTTP | code |
| --- | --- | --- |
| 이름 없음 · 20자 초과 · 단위 없음 · 시작 진도 음수 | 400 | `COMMON400` |
| `CUSTOM`인데 단위 이름 없음 | 400 | `TUTORING400_5` |
| 과외 없음 · 남의 과외 · 삭제됨 | 404 | `TUTORING404_2` |
| 종료한 과외 | 409 | `TUTORING409_2` |
| 이미 5권 | 409 | `TUTORING409_5` |

### 받는 사람 링크 끄기 — `DELETE /api/v1/tutorings/{tutoringId}/participants/{participantId}/link` (`200`, `TUTORING200_13`)

학생 상세 '받는 사람'의 링크를 끈다 (링크 토큰 폐기). 요청 본문 · 응답 결과 없음.

- 끈 링크로는 학부모 · 학생 화면이 열리지 않는다 (`PARTICIPANT404_1`).
- 그 받는 사람에게는 카톡을 만들 수 없다 (공유 받는 사람에서 빠진다).
- 그 받는 사람이 받아 둔 학부모 캘린더 구독 주소도 함께 폐기한다 (주소는 바로 404).
- 학생 상세 `receiveStatus`는 `LINK_REVOKED`. 아래 '받는 사람 링크 다시 발급'으로 새 링크를 만들 수 있다.

| 상황 | HTTP | code |
| --- | --- | --- |
| 과외 없음 · 남의 과외 · 삭제됨 | 404 | `TUTORING404_2` |
| 이 과외의 받는 사람이 아님 · 삭제된 받는 사람 | 404 | `TUTORING404_4` |

### 받는 사람 링크 다시 발급 — `POST /api/v1/tutorings/{tutoringId}/participants/{participantId}/link` (`201`, `TUTORING201_5`)

끈 링크(`LINK_REVOKED`)를 새 링크로 다시 만든다. 요청 본문 · 응답 결과 없음.

- 새 토큰이라 예전 링크는 계속 열리지 않는다.
- 초대 수락 · 수신 동의 · 보호자 동의는 그대로 둔다. 끄기 전 '링크로 보는 중'이었으면 다시 '링크로 보는 중'이다.
- 캘린더 구독 주소는 되살리지 않는다. 학부모가 새 링크에서 다시 [캘린더에 추가]하면 새 주소가 발급된다.
- 이어서 초대 다시 보내기(`POST /shares`, `INVITE_RESEND`, 이 `participantId`)로 새 링크를 보낸다.
- 링크가 켜져 있으면 바꾸지 않는다.

| 상황 | HTTP | code |
| --- | --- | --- |
| 과외 없음 · 남의 과외 · 삭제됨 | 404 | `TUTORING404_2` |
| 이 과외의 받는 사람이 아님 · 삭제된 받는 사람 | 404 | `TUTORING404_4` |
| 종료한 과외 | 409 | `TUTORING409_2` |
| 링크가 켜져 있음 | 409 | `TUTORING409_6` |

### 학부모 번호 수정 — `PUT /api/v1/tutorings/{tutoringId}/participants/{participantId}/phone` (`200`, `TUTORING200_15`)

학생 상세 '받는 사람'에서 학부모 번호를 고친다 (3차 QA, #247). `participantId`는 학생 상세 `receivers`의 학부모 ID다.

```json
{ "phone": "010-0000-0009" }
```

- 번호만 바꾼다. 링크 · 초대 수락 · 호칭은 그대로다. 하이픈은 지우고 저장한다. 응답 `result`는 `null`이다.

| 상황 | HTTP | code |
| --- | --- | --- |
| 번호 없음 · 형식이 다름 | 400 | `COMMON400` |
| 같은 과외의 다른 받는 사람(학부모 · 학생) 번호와 같음 | 400 | `TUTORING400_3` |
| 과외 없음 · 남의 과외 · 삭제됨 / 이 과외의 학부모가 아님 (학생 ID 포함) | 404 | `TUTORING404_2` / `TUTORING404_4` |
| 종료한 과외 | 409 | `TUTORING409_2` |

### 학생 번호 추가 · 수정 — `PUT /api/v1/tutorings/{tutoringId}/student-phone` (`200`, `TUTORING200_14`)

과외를 만든 뒤 학생 번호를 넣거나 바꾼다.

```json
{ "phone": "010-0000-0003" }
```

- 학생 받는 사람이 없으면 만들고 링크를 발급한다. 이어서 학생 초대 카톡(`POST /shares`, `INVITE`, 응답의 `participantId`)을 보낼 수 있다. 만 14세 미만 학생은 초대 대신 학부모 동의로 수락되고, 동의 전에 보내면 `SHARE409_6`이다 ([share.md](./share.md)).
- 학생 받는 사람이 있으면 번호만 바꾼다. 링크 · 초대 수락 · 보호자 동의는 그대로다.
- 하이픈은 지우고 저장한다. 응답은 `{ participantId }`이다.

| 상황 | HTTP | code |
| --- | --- | --- |
| 번호 없음 · 형식이 다름 | 400 | `COMMON400` |
| 학부모 번호와 같음 | 400 | `TUTORING400_3` |
| 과외 없음 · 남의 과외 · 삭제됨 | 404 | `TUTORING404_2` |
| 종료한 과외 | 409 | `TUTORING409_2` |

### 수업 종료 — `POST /api/v1/tutorings/{tutoringId}/end` (`200`, `TUTORING200_8`)

학생 상세 맨 아래 [수업 종료] → 'OO 학생 수업을 종료할까요?' 시트(7.1.2). 시트 금액은 학생 상세 `endPreview`를 쓴다.

```json
{ "createFinalReport": true }
```

```json
{
  "tutoringId": 31, "status": "ENDED", "endedAt": "2026-12-14T20:00:00", "linkExpiresAt": "2027-01-13T20:00:00",
  "settlement": {
    "recognizedCount": 5, "reportId": 430,
    "invoice": { "invoiceId": 520, "invoiceName": "마지막 정산", "amount": 225000 },
    "refundableAmount": 0
  }
}
```

한 트랜잭션에서 과외 행을 잠그고 처리한다.
- 이번 사이클 인정 회차 n이 **0이면** 정산 · 리포트 없이 종료한다(`settlement: null`, 사이클은 그대로). 선불 이번 사이클 청구가 입금 전이면 그 청구를 취소하고, 입금했으면 정산 회차 전부를 돌려 드릴 금액으로 남긴다.
- **n > 0이면** 이번 사이클을 닫고(다음 사이클은 열지 않음) `createFinalReport`면 마지막 정산 리포트를 만든다(리포트 탭 '발송 대기').
  - 후불: '마지막 정산'(`FINAL`) 청구 = n × 회당 단가.
  - 선불 · 이번 사이클 청구 입금 전: 청구액을 n × 회당 단가로 바꾼다(조정 기록 `adjusted_by = SYSTEM`, 사유 '수업 종료 · 진행한 n회만 청구').
  - 선불 · 받은 돈이 n × 회당 단가 이상: 청구를 받은 돈으로 마감한다(일부 입금이면 청구액을 받은 돈으로 낮춤). 그리고 `refundable_amount = min((정산 회차 − n) × 회당 단가, 받은 돈 − n × 회당 단가)`를 남겨 앱 밖에서 직접 돌려 드린다. 다 받았으면 명세의 '남은 k회 × 회당 단가'와 같다.
  - 선불 · 받은 돈이 그보다 적음(일부 입금): 청구액을 n × 회당 단가로 바꾸고, 남은 금액은 계속 받는다.
- 과외를 `ENDED`로 바꾸고, 모든 참여자 링크를 **종료 + 30일 뒤 만료**한다(그동안 보기만 가능).
- 앞으로의 수업(기능명세서 '앞으로의 수업 · 보강 요청 삭제')
  - 선택 대기 · 다른 날짜 요청 보강 요청은 지운다.
  - 보내기 전(`REQUESTED`) 시간 바꾸기는 취소한다.
  - 저장된 예정 회차(보강 예정 · 시간을 바꾼 회차)를 그 회차의 시간 바꾸기 이력 · 고른 보강 요청과 함께 지운다. 휴강 · 기록한 회차는 남는다.
  - 종료일 뒤의 계산 회차는 만들지 않는다.
  - 종료 과외는 캘린더 피드 · 학부모 링크 일정에서 빠진다. 일정 탭에는 종료일까지의 기록 · 휴강만 남는다 (종료일 뒤 휴강은 숨김).
- **새 기록 불가**(피그마 S13): 종료한 과외는 회차 찾기(`LessonCalendar.findLesson`)가 어떤 회차도 찾지 않는다. 그래서 기록 화면 · 기록 저장 · 휴강 · 보강 요청 · 시간 바꾸기가 모두 막힌다. 기록은 저장 회차 `RECORD404_4` · 반복 일정 회차 `RECORD400_1`('일정에 없는 날짜'), 휴강 · 시간 바꾸기는 `SESSION404_1`, 보강은 `MAKEUP404_1`이다.
- 확인 대기 · 미입금 청구는 그대로 두고 수입 탭에서 계속 확인한다.
- `Idempotency-Key`는 선택이다.

| 상황 | HTTP | code |
| --- | --- | --- |
| `createFinalReport` 없음 | 400 | `COMMON400` |
| 과외 없음 · 남의 과외 · 삭제됨 | 404 | `TUTORING404_2` |
| 이미 종료한 과외 | 409 | `TUTORING409_2` |
---

## 과외 임시 저장 (1.2.2 · 7.1.1)

두 번째 학생부터는 구독이다. 과외 만들기가 `TUTORING402_1`이면 프론트는 T-33 구독 시트(금액 · 계좌는 [결제 안내](./payment.md) `product=SUBSCRIPTION`)를 띄우고, [입금했어요]가 입력한 과외를 저장하면서 구독 결제 요청을 만든다. 관리자가 승인하면 학생 탭 카드의 [이어서 만들기]가 저장한 값에 `draftId`를 붙여 `POST /tutorings`를 부른다.

### 과외 임시 저장 — `POST /api/v1/tutoring-drafts` (`201`, `TUTORING201_2`)

본문은 과외 만들기와 **같은 구조 · 같은 검증**이다 (`draftId`는 보내지 않는다, 있으면 `TUTORING400_4`). 저장본은 선생님당 1건이고 다시 저장하면 덮어쓴다. 같은 트랜잭션에서 구독 결제 요청(승인 대기, `payment_requests.tutoring_draft_id` 연결)을 만든다. 저장해도 아무것도 열리지 않는다.

```json
{
  "draftId": 9, "studentName": "박도윤",
  "paymentRequest": { "paymentRequestId": 4, "product": "SUBSCRIPTION", "productName": "구독", "amount": 4900, "depositorName": "한서윤", "status": "PENDING", "requestedAt": "2026-12-14T00:41:10", "processedAt": null }
}
```

| 상황 | HTTP | code |
| --- | --- | --- |
| 본문 검증 실패 | 400 | `COMMON400` · `TUTORING400_*` (과외 만들기와 같음) |
| 구독 결제가 이미 승인 대기 | 402 | `TUTORING402_2` |
| 프로필 없음 | 404 | `TUTORING404_1` |
| 구독이 필요 없음 (수업 중 과외 0개 또는 구독 이용 중 · 유예) — 바로 과외를 만들면 된다 | 409 | `TUTORING409_1` |

### 저장해 둔 과외 — `GET /api/v1/tutoring-drafts/current` (`200`, `TUTORING200_6`)

학생 탭 맨 위 카드 'OO 과외 · 저장해 둔 정보'. 저장본이 없거나 이미 사용했으면 `result`가 `null`이다.

```json
{
  "draftId": 9, "studentName": "박도윤", "status": "APPROVED", "paymentRequestId": 5, "savedAt": "2026-12-14T00:41:10",
  "payload": { "preset": { }, "student": { }, "schedules": [ { "dayOfWeek": 2, "startTime": "17:00", "endTime": "18:30" } ], "...": "과외 만들기 본문 그대로" }
}
```

| `status` | 카드 | 조건 (계산, 저장 안 함) |
| --- | --- | --- |
| `PENDING` | '구독 입금 확인 중 · 확인되면 이어서 만들 수 있어요' + 승인 대기 배지 | 구독 결제 승인 대기 |
| `APPROVED` | '구독이 시작됐어요 · 이어서 초대까지 마무리해요' + [이어서 만들기] | 구독 이용 중 · 유예 |
| `REJECTED` | '입금 확인 못 함' + [다시 입금했어요] → `POST /payment-requests {"product":"SUBSCRIPTION"}` | 가장 최근 구독 요청이 반려 |
| `PAYMENT_REQUIRED` | 다시 입금 안내 | 그 외 (구독 만료 등) |

- `paymentRequestId`: 가장 최근 구독 결제 요청 (입금 확인 화면 T-32로 갈 때).
- `payload`의 시각은 `HH:mm`으로 내려간다. 그대로 다시 보내면 된다.

### 저장해 둔 과외 지우기 — `DELETE /api/v1/tutoring-drafts/{draftId}` (`200`, `TUTORING200_11`)

학생 탭 '저장해 둔 과외' 카드의 [지우기] → 토스트 '저장한 과외 정보를 지웠어요' (피그마 S22, 7.1.1). 요청 본문 · `result` 없음.

- 저장본 행을 지운다. 학부모 연락처가 들어 있어서 상태만 바꾸지 않고 지운다 (탈퇴 처리와 같은 방식).
- 카드 상태(`PENDING` · `APPROVED` · `REJECTED` · `PAYMENT_REQUIRED`)와 관계없이 지울 수 있다.
- **구독 결제 요청은 그대로 남는다.** `payment_requests.tutoring_draft_id`만 FK `ON DELETE SET NULL`로 비워진다.
  - 승인 대기 중에 지워도 입금은 운영자가 그대로 처리한다.
  - 승인되면 구독만 시작되고, 카드는 다시 생기지 않는다.
- 지운 뒤 `GET /tutoring-drafts/current`의 `result`는 `null`이다.

| 상황 | HTTP | code |
| --- | --- | --- |
| `draftId`가 숫자가 아님 | 400 | `COMMON400` |
| 저장본이 없음 · 남의 저장본 · 이미 사용함(과외를 만듦) | 404 | `TUTORING404_3` |

