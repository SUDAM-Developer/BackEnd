-- 학년 '기타'(0, 초1~5를 여기에 입력)도 만 14세 미만으로 보고 보호자 동의 대상에 넣었다 (Tutoring.needsGuardianConsent).
-- V18은 학년 '기타'를 빼고 정리했으므로, 이 학생에게 만들고 보내지 않은 초대 기록도 이제 보낼 수 없어(SHARE409_6)
-- 홈 '안 보낸 카톡'에 계속 남는다. V18과 같이 보내지 않기로 정리한다.
-- 보호자 동의했지만 초대 수락 대기로 남은 학생은 학년과 상관없이 V18이 이미 정리했다.
UPDATE `link_shares` ls
    JOIN `participants` p ON p.`id` = ls.`participant_id`
    JOIN `tutorings` t ON t.`id` = p.`tutoring_id`
SET ls.`status` = 'DISMISSED'
WHERE ls.`status` = 'REQUESTED'
  AND ls.`kind` IN ('INVITE', 'INVITE_RESEND')
  AND p.`role` = 'STUDENT'
  AND t.`grade_level` = 0;
