package com.sudam.domain.curriculum.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 커리큘럼 설정값 (sudam.curriculum).
 *
 * @param feePerLesson 과외 만들기 미리 채움의 수업료 예시 회당 단가 (11.4.3, 45,000원)
 */
@ConfigurationProperties(prefix = "sudam.curriculum")
public record CurriculumProperties(int feePerLesson) {
}
