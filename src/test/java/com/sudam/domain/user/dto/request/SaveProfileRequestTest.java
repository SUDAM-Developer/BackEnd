package com.sudam.domain.user.dto.request;

import com.sudam.domain.user.enums.Subject;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import jakarta.validation.constraints.Pattern;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("SaveProfileRequest 이름 형식 검증")
class SaveProfileRequestTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        factory.close();
    }

    @ParameterizedTest(name = "[{index}] {0}")
    @ValueSource(strings = {"한서윤", "Kim", "QA선생님"})
    @DisplayName("한글 · 영문으로만 된 이름은 통과한다")
    void 한글_영문_이름은_통과(String name) {
        // when
        Set<ConstraintViolation<SaveProfileRequest>> violations = validator.validate(request(name));

        // then
        assertThat(violations).isEmpty();
    }

    @ParameterizedTest(name = "[{index}] {0}")
    @ValueSource(strings = {"한서윤!", "한 서윤", "한서윤1", "ㄱㄴㄷ", "한서윤😀"})
    @DisplayName("특수문자 · 공백 · 숫자 · 자모 단독이 있으면 name 형식 위반이다")
    void 특수문자_공백_숫자_자모가_있으면_거절(String name) {
        // when
        Set<ConstraintViolation<SaveProfileRequest>> violations = validator.validate(request(name));

        // then
        assertThat(violations).singleElement().satisfies(violation -> {
            assertThat(violation.getPropertyPath().toString()).isEqualTo("name");
            assertThat(violation.getConstraintDescriptor().getAnnotation()).isInstanceOf(Pattern.class);
        });
    }

    private static SaveProfileRequest request(String name) {
        return new SaveProfileRequest(name, List.of(Subject.MATH), null);
    }
}
