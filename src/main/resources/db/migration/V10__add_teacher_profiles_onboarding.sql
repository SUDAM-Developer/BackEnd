-- 가입 마지막 단계 선택 · 첫 과외 준비 카드 (#127, 1.1.5 · 11.1.1 · 11.1.2).
-- onboarding_stage: NULL = 아직 고르지 않음(가입 중). PREPARING이고 과외를 만든 적이 없으면 준비 중 홈 + 탭 잠금.
-- prep_card_hidden_at: 준비 카드 ✕ 시각 (4/4 완료 뒤에만).
ALTER TABLE `teacher_profiles`
    ADD COLUMN `onboarding_stage` enum('PREPARING','TEACHING') DEFAULT NULL AFTER `subjects`,
    ADD COLUMN `prep_card_hidden_at` datetime(6) DEFAULT NULL AFTER `intro_unlocked_at`;

-- 단계 선택이 생기기 전에 가입한 선생님은 이미 과외 중으로 본다 (갑자기 잠기지 않게).
UPDATE `teacher_profiles` SET `onboarding_stage` = 'TEACHING';
