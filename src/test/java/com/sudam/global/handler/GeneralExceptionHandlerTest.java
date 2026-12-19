package com.sudam.global.handler;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.sudam.global.exception.ProjectException;
import com.sudam.global.exception.code.GeneralErrorCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("GeneralExceptionHandler 도메인 예외 로그 레벨")
class GeneralExceptionHandlerTest {

    private final GeneralExceptionHandler handler = new GeneralExceptionHandler();
    private final Logger logger = (Logger) LoggerFactory.getLogger(GeneralExceptionHandler.class);
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

    @BeforeEach
    void setUp() {
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void tearDown() {
        logger.detachAppender(appender);
    }

    @Test
    @DisplayName("5xx 도메인 예외는 스택 트레이스와 함께 ERROR로 남긴다")
    void 서버_오류는_error() {
        // when
        handler.handleProjectException(new ProjectException(GeneralErrorCode.INTERNAL_SERVER_ERROR));

        // then
        ILoggingEvent event = appender.list.getFirst();
        assertThat(event.getLevel()).isEqualTo(Level.ERROR);
        assertThat(event.getThrowableProxy()).isNotNull();
    }

    @Test
    @DisplayName("4xx 도메인 예외는 스택 트레이스 없이 WARN으로 남긴다")
    void 클라이언트_오류는_warn() {
        // when
        handler.handleProjectException(new ProjectException(GeneralErrorCode.NOT_FOUND));

        // then
        ILoggingEvent event = appender.list.getFirst();
        assertThat(event.getLevel()).isEqualTo(Level.WARN);
        assertThat(event.getThrowableProxy()).isNull();
    }
}
