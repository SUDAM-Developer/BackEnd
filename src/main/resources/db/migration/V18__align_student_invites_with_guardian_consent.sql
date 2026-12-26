-- '보호자 동의 = 학생 초대 수락' 정책(만 14세 미만 학생에게는 초대를 보내지 않음) 전에 쌓인 데이터를 맞춘다 (PR #215 리뷰).
-- 현재 학년 = 학년 + (올해 학년도 - 입력 학년도). 학년도는 3월에 시작한다 (GradeLabel · SchoolYear와 같은 계산). 학년 '기타'(0)는 제외한다.

-- 1) 만 14세 미만(현재 학년 초1~중2) 학생에게 만들고 보내지 않은 초대 기록은 이제 보낼 수 없어(SHARE409_6)
--    홈 '안 보낸 카톡'에 계속 남는다. 보내지 않기로 정리한다.
UPDATE `link_shares` ls
    JOIN `participants` p ON p.`id` = ls.`participant_id`
    JOIN `tutorings` t ON t.`id` = p.`tutoring_id`
SET ls.`status` = 'DISMISSED'
WHERE ls.`status` = 'REQUESTED'
  AND ls.`kind` IN ('INVITE', 'INVITE_RESEND')
  AND p.`role` = 'STUDENT'
  AND t.`grade_level` <> 0
  AND t.`grade_level` + (IF(MONTH(CURDATE()) >= 3, YEAR(CURDATE()), YEAR(CURDATE()) - 1) - t.`grade_school_year`)
      BETWEEN 1 AND 8;

-- 2) 이미 보호자 동의했지만 초대 수락 대기로 남은 학생은 초대 수락으로 맞춘다. 수락 시각은 동의 시각이다.
UPDATE `participants`
SET `notification_consent`    = 'AGREED',
    `notification_consent_at` = `guardian_consent_at`,
    `updated_at`              = NOW(6)
WHERE `role` = 'STUDENT'
  AND `guardian_consent_at` IS NOT NULL
  AND `notification_consent` = 'PENDING';
