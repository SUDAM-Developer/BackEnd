package com.sudam.global.seed;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("SeedOrQaLoginEnabledCondition 시드 · QA 로그인 중 하나라도 켜지면 시드 서비스 빈 생성")
class SeedOrQaLoginEnabledConditionTest {

    // 시드 서비스는 레포지토리 의존성이 많아서, 같은 조건을 단 빈 설정으로 조건만 확인한다.
    @Configuration
    @Conditional(SeedOrQaLoginEnabledCondition.class)
    static class ConditionalTarget {
    }

    @ParameterizedTest(name = "seed={0}, qa-login={1} → 빈 {2}")
    @CsvSource({
            "true, false, true",
            "false, true, true",
            "true, true, true",
            "false, false, false",
            "'', '', false",
    })
    @DisplayName("둘 중 하나라도 true면 빈이 생기고, 둘 다 false이거나 비었으면 생기지 않는다")
    void 조건(String seed, String qaLogin, boolean expected) {
        // when & then
        new ApplicationContextRunner()
                .withUserConfiguration(ConditionalTarget.class)
                .withPropertyValues("sudam.seed.enabled=" + seed, "sudam.qa-login.enabled=" + qaLogin)
                .run(context -> assertThat(context.getBeansOfType(ConditionalTarget.class)).hasSize(expected ? 1 : 0));
    }
}
