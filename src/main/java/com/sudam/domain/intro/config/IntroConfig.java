package com.sudam.domain.intro.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(IntroProperties.class)
public class IntroConfig {
}
