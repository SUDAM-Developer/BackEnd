package com.sudam.global.seed;

import org.springframework.boot.autoconfigure.condition.AnyNestedCondition;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

// 시드(sudam.seed.enabled)나 QA 로그인(sudam.qa-login.enabled) 중 하나라도 켜지면 맞는 조건. QA 계정 qa-seed가 시드 서비스를 쓴다.
class SeedOrQaLoginEnabledCondition extends AnyNestedCondition {

    SeedOrQaLoginEnabledCondition() {
        super(ConfigurationPhase.REGISTER_BEAN);
    }

    @ConditionalOnProperty(prefix = "sudam.seed", name = "enabled", havingValue = "true")
    static class SeedEnabled {
    }

    @ConditionalOnProperty(prefix = "sudam.qa-login", name = "enabled", havingValue = "true")
    static class QaLoginEnabled {
    }
}
