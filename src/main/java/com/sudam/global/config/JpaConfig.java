package com.sudam.global.config;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.auditing.DateTimeProvider;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

@Configuration
@EnableJpaAuditing(dateTimeProviderRef = "auditingDateTimeProvider")
public class JpaConfig {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    /***
     * 함수 기능: createdAt · updatedAt을 서비스와 같은 Clock 빈으로 채운다.
     *          기본 DateTimeProvider는 시스템 시계라 테스트가 Clock을 고정해도 생성일은 실제 날짜로 찍혔다 (#81).
     *          Clock 빈이 없는 슬라이스 테스트(JpaConfig만 Import)는 ClockConfig와 같은 서울 시스템 시계를 쓴다.
     * @param clockProvider 주입된 Clock (운영: ClockConfig, 테스트: Clock.fixed)
     * @return Auditing 시각 제공자
     */
    @Bean
    public DateTimeProvider auditingDateTimeProvider(ObjectProvider<Clock> clockProvider) {
        Clock clock = clockProvider.getIfAvailable(() -> Clock.system(SEOUL));
        return () -> Optional.of(LocalDateTime.now(clock));
    }
}
