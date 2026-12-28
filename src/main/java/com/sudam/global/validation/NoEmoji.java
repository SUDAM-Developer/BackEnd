package com.sudam.global.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 이모지를 쓸 수 없는 칸 (이름처럼 카카오톡 · 리포트에 그대로 나가는 값). 메모 칸에는 붙이지 않는다.
 * null과 빈 값은 통과한다 (필수 검사는 {@code @NotBlank}가 한다).
 */
@Documented
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.METHOD, ElementType.RECORD_COMPONENT, ElementType.TYPE_USE})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = NoEmojiValidator.class)
public @interface NoEmoji {

    String message() default "이모지는 쓸 수 없습니다.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
