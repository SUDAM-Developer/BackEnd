package com.sudam.global.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.util.regex.Pattern;

/**
 * {@link NoEmoji} 검사. 숫자 · '#' · '*'는 유니코드에서 이모지 성질(IsEmoji)을 갖지만 글자이므로 막지 않고,
 * 키캡(1️⃣)이 되게 하는 결합 문자(U+20E3)로 가려낸다.
 */
public class NoEmojiValidator implements ConstraintValidator<NoEmoji, CharSequence> {

    // 그림 문자, 피부색(1F3FB~1F3FF), 국기(1F1E6~1F1FF), 이모지 표시 선택자(FE0F), 키캡(20E3)
    private static final Pattern EMOJI = Pattern.compile(
            "[\\p{IsExtended_Pictographic}\\p{IsEmoji_Modifier}\\x{1F1E6}-\\x{1F1FF}\\x{FE0F}\\x{20E3}]");

    @Override
    public boolean isValid(CharSequence value, ConstraintValidatorContext context) {
        return value == null || !EMOJI.matcher(value).find();
    }
}
