package com.sudam.global.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * @Async를 켠다. 실행기는 Spring Boot가 만드는 applicationTaskExecutor(기본 스레드 8개)를 쓴다.
 * 지금은 정산 리포트 AI 초안 생성(ReportCommentDraftListener)만 쓴다.
 * 요청 스레드의 MDC(traceId · userId)는 MdcTaskDecorator가 비동기 스레드로 넘긴다 (Boot가 실행기에 자동 적용).
 */
@Configuration
@EnableAsync
public class AsyncConfig {
}
