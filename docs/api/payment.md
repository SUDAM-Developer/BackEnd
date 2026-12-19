# API — 결제

> 공통 규칙 · 응답 형식 · 성공/에러 코드: [README](./README.md) · 테이블: [ERD 결제](../erd/payment.md)

계좌이체 + 수담 수동 승인. PG가 없다. 선생님이 [입금했어요]를 누르면 승인 대기 요청만 생기고 **아무것도 열리지 않는다.** 운영자(`users.is_admin`)가 통장을 확인하고 승인해야 소개서 · 이용권 · 구독이 열린다 (11.5).

| 상품 `product` | 이름 | 가격 (설정값, 예시) | 승인하면 |
| --- | --- | --- | --- |
| `BUNDLE` | 소개서 전문 + 커리큘럼 | 12,900원 | 소개서 전문 열림 + 커리큘럼 이용권 1개 |
| `CURRICULUM_PASS` | 커리큘럼 이용권 | 9,900원 | 커리큘럼 이용권 1개 |
| `SUBSCRIPTION` | 구독 | 월 4,900원 | 첫 승인이면 구독 시작, 이후 결제일 1개월 연장 |

가격 · 유예 일수 · 수담 입금 계좌는 `sudam.payment.*` 설정값이다 (입금 계좌는 `.env`의 `PAYMENT_ACCOUNT_*`). 결제 요청에는 요청 시점 금액 · 입금자명(프로필 이름)을 복사해 둔다.

## 선생님

| 메서드 | 경로 | 코드 | 설명 |
| --- | --- | --- | --- |
| `GET` | `/api/v1/payment-requests/checkout?product=` | `PAYMENT200_1` | 결제 · 입금 안내 (T-31, 구독은 T-33 시트) |
| `POST` | `/api/v1/payment-requests` | `PAYMENT201_1` · `PAYMENT200_2` | [입금했어요] |
| `GET` | `/api/v1/payment-requests/{paymentRequestId}` | `PAYMENT200_3` | 입금 확인 화면 (T-32) |
| `GET` | `/api/v1/payment-requests` | `PAYMENT200_4` | 입금 내역 (설정, 최신순) |
| `POST` | `/api/v1/curriculum-passes/{passId}/extensions` | `PAYMENT200_8` | 이용권 1개월 연장 (1회) |

**결제 · 입금 안내** — `product` 필수.

```json
{
  "product": "CURRICULUM_PASS", "productName": "커리큘럼 이용권", "amount": 9900, "depositorName": "한서윤",
  "account": { "bankName": "카카오뱅크", "accountNumber": "3333-00-0000000", "accountHolder": "수담(김나연)" },
  "introUnlocked": false, "bundleUpgradeAmount": 12900, "pendingRequestId": null
}
```

- `bundleUpgradeAmount`: 이용권 결제이고 소개서가 아직 안 열렸을 때만 묶음 가격 ('소개서 전문도 함께 받기 · 3,000원만 더하면' 카드). 그 외 `null`.
- `pendingRequestId`: 같은 상품이 이미 승인 대기면 그 요청 ID. 프론트는 결제 화면 대신 입금 확인(T-32)으로 간다 (11.5.1 진입).
- `USER404_2` 프로필 없음 / `COMMON400` 없는 상품.

**[입금했어요]** — 요청 `{ "product": "BUNDLE" }`. 응답은 결제 요청 한 건.

- [커리큘럼 초안 받기]에서 결제 화면으로 왔으면 `{ "product": "CURRICULUM_PASS", "consultStudentId": 12 }`처럼 상담 학생을 함께 보낸다(선택). 승인 후 [커리큘럼 받기]가 응답의 `consultStudentId`로 `POST /consult-students/{id}/curriculum`을 부른다 (11.5.2). 내 상담 학생이 아니면 `CONSULT404_1`. 구독(`SUBSCRIPTION`)이면 무시한다. 이미 승인 대기 중인 같은 상품을 돌려줄 때는 새로 연결하지 않는다.

```json
{
  "paymentRequestId": 50, "product": "BUNDLE", "productName": "소개서 전문 + 커리큘럼", "amount": 12900,
  "depositorName": "한서윤", "status": "PENDING", "requestedAt": "2026-12-14T14:10:00", "processedAt": null,
  "consultStudentId": null
}
```

- 새로 만들면 `201` · `PAYMENT201_1`. 같은 상품이 이미 승인 대기면 새로 만들지 않고 그 요청을 `200` · `PAYMENT200_2`로 준다 (두 번 누름). 동시 요청은 프로필 행 잠금으로 한 줄로 세우고, DB 유일 제약(teacher_id, pending_key)이 마지막 방어선이다.
- 반려된 뒤 다시 누르면 새 요청이다 (이력 유지).
- `COMMON400` 상품 없음 (`result.product`) / `USER404_2` / `PAYMENT409_2` 소개서가 이미 열렸는데 묶음 (소개서 단품은 팔지 않으므로 이용권으로 결제).

**입금 확인 · 입금 내역** — 응답 모양은 [입금했어요]와 같다. `status`: `PENDING` 승인 대기 / `APPROVED` 승인 (`processedAt` = 승인 시각) / `REJECTED` 확인 못 함 ([다시 요청하기] → 새 요청). 반려 사유는 선생님에게 내려주지 않는다 (운영자가 카톡으로 연락). 다른 선생님의 요청은 `PAYMENT404_1`.

**이용권 연장** — 사용 전 · 만료 전 · 연장 0회일 때만 기한 + 1개월. 응답은 이용권 한 개 (설정 조회 `curriculumPass.items[]`와 같은 모양).

```json
{ "passId": 1, "status": "AVAILABLE", "expiresAt": "2027-02-14T15:02:00", "extended": true, "extendable": false, "usedStudentName": null }
```

- `PAYMENT404_2` 없거나 내 이용권이 아님 / `PAYMENT409_3` 사용함 · 만료 · 이미 연장.

## 관리자 (`users.is_admin`)

권한은 토큰 역할이 아니라 DB의 `users.is_admin`으로 본다 (DB에서 켜면 재로그인 없이 반영). 아니면 `PAYMENT403_1`. 관리자 화면 · 슬랙 알림은 방식이 정해지면 붙인다.

| 메서드 | 경로 | 코드 | 설명 |
| --- | --- | --- | --- |
| `GET` | `/api/v1/admin/payment-requests?status=&page=0&size=20` | `PAYMENT200_5` | 목록 |
| `POST` | `/api/v1/admin/payment-requests/{paymentRequestId}/approval` | `PAYMENT200_6` | 승인 |
| `POST` | `/api/v1/admin/payment-requests/{paymentRequestId}/rejection` | `PAYMENT200_7` | 반려 |

**목록** — 승인 대기 먼저 오래된 순, 처리된 요청은 최근 처리 순. `status`(선택)로 거른다. `size` 1~100 (`COMMON400`).

```json
{
  "items": [ {
    "paymentRequestId": 50, "teacherId": 1, "teacherName": "한서윤", "kakaoEmail": "teacher@sudam.app",
    "depositorName": "한서윤", "product": "BUNDLE", "productName": "소개서 전문 + 커리큘럼", "amount": 12900,
    "status": "PENDING", "requestedAt": "2026-12-14T14:10:00", "processedAt": null, "rejectReason": null
  } ],
  "page": 0, "size": 20, "totalCount": 1, "hasNext": false
}
```

**승인** — 요청 행을 잠그고 승인 대기일 때만 처리한다 (두 번째 승인 · 반려는 `PAYMENT409_1`). 한 트랜잭션에서 처리자 · 시각 기록과 효과를 함께 적용한다.
- `BUNDLE`: `teacher_profiles.intro_unlocked_at` = 승인 시각(비어 있을 때만) + 이용권 1개 (기한 = 승인 시각 + 1개월)
- `CURRICULUM_PASS`: 이용권 1개
- `SUBSCRIPTION`: 구독이 없으면 시작 (시작일 = 승인일, 다음 결제일 = 승인일 + 1개월). 있으면 결제일 전 · 유예 중이면 다음 결제일 + 1개월, 만료 · 해지 뒤면 승인일 + 1개월 (해지였으면 이용 중으로 되돌림)
- 승인 · 반려 모두 `PaymentRequestProcessedEvent`를 발행한다. 승인이면 `PaymentPushListener`가 커밋 뒤 선생님께 웹 푸시(8.2.3)를 보낸다: 묶음 '입금이 확인됐어요 · 소개서 전문이 열렸어요' / 이용권 '입금이 확인됐어요 · 학생 정보를 넣고 커리큘럼을 받아 보세요' / 구독 '구독이 시작됐어요 · {학생} 과외를 마저 만들 수 있어요'(연결된 과외 저장본이 없으면 보내지 않음). 반려는 보내지 않는다 (#162).

**반려** — 본문 선택 `{ "reason": "입금자명 다름" }` (200자 이내, `COMMON400` · `result.reason`). 공백뿐이면 사유 없음.

공통 에러: `PAYMENT403_1` 관리자 아님 / `PAYMENT404_1` 요청 없음 / `PAYMENT409_1` 이미 처리함.

## 상태 계산 (저장하지 않음)

설정 조회(`GET /users/me/settings`, [user.md](./user.md))가 같은 계산을 쓴다.

| 묶음 | 값 |
| --- | --- |
| 소개서 `intro.status` | `UNLOCKED` 묶음 승인됨 / `PENDING` 묶음 승인 대기 / `NONE`. 진단만 본 상태는 소개서 작업에서 추가 |
| 이용권 `items[].status` | `USED` 사용함 / `EXPIRED` 미사용 · 기한 지남 / `AVAILABLE`. `extendable` = AVAILABLE이고 연장 0회 |
| 구독 `subscription.status` | `NONE` 없음(학생 1명 무료) / `ACTIVE` 오늘 < 결제일 / `GRACE` 결제일 + 유예 7일 전 / `EXPIRED` 그 뒤 또는 해지 |
