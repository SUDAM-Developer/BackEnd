-- 회원 탈퇴 데이터 정리 (#174). 이 수정 전에 탈퇴한 선생님(users.withdrawn_at IS NOT NULL)의 데이터를
-- 탈퇴 처리(WithdrawalDataPurger)와 같은 범위로 파기한다. 데이터만 바꾸고 스키마는 바꾸지 않는다.
-- 이미 정리된 행은 조건에서 빠지므로 다시 실행해도 결과가 같다(멱등). tutorings.teacher_id 값은 users.id다.

-- 1. 학부모 캘린더 구독 폐기 (revokeForParticipant와 같게 revoked_at만 채운다)
UPDATE calendar_subscriptions cs
    JOIN participants p ON p.id = cs.participant_id
    JOIN tutorings t ON t.id = p.tutoring_id
    JOIN users u ON u.id = t.teacher_id
SET cs.revoked_at = NOW(6)
WHERE u.withdrawn_at IS NOT NULL
  AND cs.revoked_at IS NULL;

-- 2. 회차 진도 · 기록 삭제 (다른 테이블이 가리키지 않는다)
DELETE sp
FROM session_progress sp
    JOIN sessions s ON s.id = sp.session_id
    JOIN tutorings t ON t.id = s.tutoring_id
    JOIN users u ON u.id = t.teacher_id
WHERE u.withdrawn_at IS NOT NULL;

DELETE sr
FROM session_records sr
    JOIN sessions s ON s.id = sr.session_id
    JOIN tutorings t ON t.id = s.tutoring_id
    JOIN users u ON u.id = t.teacher_id
WHERE u.withdrawn_at IS NOT NULL;

-- 3. 리포트 코멘트 파기 (리포트 행은 청구가 가리켜 남긴다). AI 초안 원본 · 부드럽게 바꾼 문장(V13)도 같은 이야기라 함께 비운다
UPDATE settlement_reports r
    JOIN tutorings t ON t.id = r.tutoring_id
    JOIN users u ON u.id = t.teacher_id
SET r.comment               = NULL,
    r.ai_draft_comment      = NULL,
    r.ai_softened_sentences = NULL
WHERE u.withdrawn_at IS NOT NULL
  AND (r.comment IS NOT NULL OR r.ai_draft_comment IS NOT NULL OR r.ai_softened_sentences IS NOT NULL);

-- 4. 선생님 일정 논리 삭제 + 메모 파기 (이미 지운 일정은 삭제 시각을 그대로 둔다)
UPDATE teacher_events e
    JOIN users u ON u.id = e.teacher_id
SET e.memo       = NULL,
    e.deleted_at = COALESCE(e.deleted_at, NOW(6))
WHERE u.withdrawn_at IS NOT NULL
  AND (e.memo IS NOT NULL OR e.deleted_at IS NULL);

-- 5. 학부모 · 학생 논리 삭제 + 연락처 · 링크 토큰 파기 (Participant.remove와 같게)
UPDATE participants p
    JOIN tutorings t ON t.id = p.tutoring_id
    JOIN users u ON u.id = t.teacher_id
SET p.phone      = NULL,
    p.link_token = NULL,
    p.removed_at = COALESCE(p.removed_at, NOW(6))
WHERE u.withdrawn_at IS NOT NULL
  AND (p.removed_at IS NULL OR p.phone IS NOT NULL OR p.link_token IS NOT NULL);

-- 6. 과외 논리 삭제 + 학생 이름 파기 (Tutoring.delete와 같게)
UPDATE tutorings t
    JOIN users u ON u.id = t.teacher_id
SET t.student_name = NULL,
    t.deleted_at   = COALESCE(t.deleted_at, NOW(6))
WHERE u.withdrawn_at IS NOT NULL
  AND (t.deleted_at IS NULL OR t.student_name IS NOT NULL);
