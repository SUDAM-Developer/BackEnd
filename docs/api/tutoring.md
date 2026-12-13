# API — 과외

> 공통 규칙 · 응답 형식 · 성공/에러 코드: [README](./README.md)

## 과외

### 과외 만들기 — `POST /api/v1/tutorings` (`201`, `TUTORING201_1`)

선생님이 학생 · 교재 · 일정 · 정산 · 계좌 · 알림 · 초대 정보를 한 번에 보내 과외를 만든다. 과외 · 일정 · 교재 · 정산 정책 · 알림 설정 · 사이클 1 · 참여자 · (선불이면) 첫 청구를 **한 트랜잭션**으로 만들고, 실패하면 전부 롤백한다. 요청 헤더 `Idempotency-Key`(UUID)가 **필수**다 (공통 '멱등 키' 절 참고). **구독 검사 (1.2.2):** 수업 중 과외(삭제 안 됨)가 1개 이상이면 구독이 이용 중 · 유예여야 한다. 아니면 구독 결제가 승인 대기일 때 `TUTORING402_2`(토스트 '구독 입금을 확인하고 있어요'), 그 외 `TUTORING402_1`(T-33 구독 시트 → 아래 '과외 임시 저장'). 프로필 잠금 안에서 세므로 동시에 두 과외를 보내도 둘 다 통과하지 않는다.

| 요청 필드 | 필수 | 제약 |
| --- | --- | --- |
| `preset.skipped` | O | boolean. `true`면 운영 방식 답을 무시한다 |
| `preset.parentUpdateAnswer` | 조건 | `EVERY_SESSION` / `AT_SETTLEMENT` / `NONE`. `skipped`가 `false`면 필수 |
| `student.name` | O | 1~10자 |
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
| `schedules[].startTime` / `endTime` | O | `HH:mm`, 10분 단위, 시작 < 종료 |
| `policy.settlementSessionCount` | O | 1~20 |
| `policy.paymentTiming` | O | `PREPAID`(선불) / `POSTPAID`(후불) |
| `policy.tuitionFee` | O | 10,000~10,000,000 (원) |
| `account.bankCode` | X | 숫자 3자리. 은행 목록(`GET /api/v1/banks`)의 `code`. '기타' 직접 입력이면 보내지 않는다 |
| `account.bankName` | O | 1~20자 |
| `account.accountNumber` | O | 숫자와 하이픈만, 숫자 10~14자리 |
| `account.accountHolder` | O | 1~20자 |
| `settings.parentUpdateFrequency` | O | `EVERY_SESSION` / `AT_SETTLEMENT` / `NONE` |
| `settings.homeworkNotifyEnabled` | O | boolean |
| `settings.unpaidReminderEnabled` | X | boolean. 없으면 `false` |
| `invite.parents[]` | O | 1~2명 |
| `invite.parents[].phone` | O | `010-?####-?####` (하이픈은 지우고 저장) |
| `invite.parents[].label` | X | `MOTHER` / `FATHER` / `GUARDIAN`. 없으면 `GUARDIAN` |
| `invite.studentPhone` | X | 학부모 번호와 같은 형식 |
| `draftId` | X | [이어서 만들기]일 때 저장해 둔 과외 ID. 내 저장본(SAVED)이 아니면 `TUTORING404_3`. 과외가 만들어지면 저장본은 사용됨 |
| `consultStudentId` / `curriculumId` | X | 아직 연결하지 않았다. 값이 오면 `TUTORING400_4` |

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
    { "participantId": 52, "role": "STUDENT", "label": null, "linkUrl": "https://sudam.app/l/..." }
  ],
  "hasPlan": false,
  "firstInvoice": {
    "invoiceId": 77, "invoiceName": "첫 8회차", "amount": 400000,
    "bankCode": "090", "bankName": "카카오뱅크", "accountLast4": "4567", "accountHolder": "한서윤"
  },
  "studentInviteQueued": false
}
```

- `isFirstTutoring`: 이 선생님의 첫 과외면 `true` (`teacher_profiles.first_tutoring_created_at`을 처음 기록할 때).
- `firstLesson`: 오늘을 포함해 가장 빠른 회차. 오늘 수업이 이미 지난 시간이어도 오늘로 돌려준다. `dayOfWeek`는 1(월)~7(일).
- `participants[]`: 학부모(`PARENT`)를 요청 순서대로, 학생(`STUDENT`)은 번호가 있을 때만 마지막에. 학생의 `label`은 `null`. `linkUrl`은 참여자별 초대 링크.
- `firstInvoice`: **선불만** 발행하고 후불이면 `null`. `invoiceName`은 `첫 {settlementSessionCount}회차`. 계좌는 `bankCode` · `bankName` · `accountLast4` · `accountHolder`로 나눠 준다 (전체 번호는 내려주지 않는다).
- `hasPlan` · `studentInviteQueued`: 아직 연결하지 않아 항상 `false`.

| 상황 | HTTP | code |
| --- | --- | --- |
| 헤더 `Idempotency-Key` 없음 · UUID 아님 / 처리 중 / 같은 키 · 다른 요청 | 400 / 409 / 422 | `IDEMPOTENCY400_1` / `IDEMPOTENCY409_1` / `IDEMPOTENCY422_1` |
| 필드 검증 실패 (`result`에 필드별 메시지, 학부모 3명 이상 포함) / 날짜 · 시간 · enum 형식 오류 (`result: null`) | 400 | `COMMON400` |
| 같은 요일 일정 두 번 | 400 | `TUTORING400_1` |
| 시작 ≥ 종료 · 10분 단위 아님 | 400 | `TUTORING400_2` |
| 같은 번호 두 번 (학부모끼리 · 학부모와 학생, 하이픈을 지운 뒤 비교) | 400 | `TUTORING400_3` |
| `consultStudentId` · `curriculumId`가 `null`이 아님 | 400 | `TUTORING400_4` |
| 기타 칸 누락 (`gradeOther` · `subjectOther` · `customUnitLabel`) / `subjects` 중복 / `skipped=false`인데 `parentUpdateAnswer` 없음 | 400 | `TUTORING400_5` |
| `account.bankCode`가 은행 목록에 없음 (형식 오류는 `COMMON400`) | 400 | `TUTORING400_6` |
| 수업 중 과외가 있고 구독이 이용 중 · 유예가 아님 / 구독 결제 승인 대기 | 402 | `TUTORING402_1` / `TUTORING402_2` |
| 선생님 프로필 없음 (등록 전) | 404 | `TUTORING404_1` |
| `draftId`가 내 저장본이 아니거나 이미 사용함 | 404 | `TUTORING404_3` |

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
  "payload": { "preset": { }, "student": { }, "schedules": [ { "dayOfWeek": 2, "startTime": "17:00:00", "endTime": "18:30:00" } ], "...": "과외 만들기 본문 그대로" }
}
```

| `status` | 카드 | 조건 (계산, 저장 안 함) |
| --- | --- | --- |
| `PENDING` | '구독 입금 확인 중 · 확인되면 이어서 만들 수 있어요' + 승인 대기 배지 | 구독 결제 승인 대기 |
| `APPROVED` | '구독이 시작됐어요 · 이어서 초대까지 마무리해요' + [이어서 만들기] | 구독 이용 중 · 유예 |
| `REJECTED` | '입금 확인 못 함' + [다시 입금했어요] → `POST /payment-requests {"product":"SUBSCRIPTION"}` | 가장 최근 구독 요청이 반려 |
| `PAYMENT_REQUIRED` | 다시 입금 안내 | 그 외 (구독 만료 등) |

- `paymentRequestId`: 가장 최근 구독 결제 요청 (입금 확인 화면 T-32로 갈 때).
- `payload`의 시각은 `HH:mm:ss`로 내려간다. 그대로 다시 보내도 된다.

