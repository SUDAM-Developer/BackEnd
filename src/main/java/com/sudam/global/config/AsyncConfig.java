package com.sudam.global.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * @Async를 켠다. 실행기는 Spring Boot가 만드는 applicationTaskExecutor(기본 스레드 8개)를 쓴다.
 * 지금은 정산 리포트 AI 초안 생성(ReportCommentDraftListener)만 쓴다.
 */
@Configuration
@EnableAsync
public class AsyncConfig {
}
