package com.sudam.domain.curriculum.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(CurriculumProperties.class)
public class CurriculumConfig {
}
