package com.sudam.global.logging;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("MdcTaskDecorator 비동기 작업 MDC 전달")
class MdcTaskDecoratorTest {

    private final MdcTaskDecorator decorator = new MdcTaskDecorator();

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    @DisplayName("다른 스레드에서 돌아도 감쌀 때의 traceId · userId가 보이고, 끝나면 그 스레드의 MDC가 비워진다")
    void 다른_스레드로_MDC_전달() throws Exception {
        // given
        MDC.put(MdcLoggingFilter.TRACE_ID, "3f9a1c2b");
        MDC.put(MdcLoggingFilter.USER_ID, "7");
        AtomicReference<Map<String, String>> during = new AtomicReference<>();
        AtomicReference<Map<String, String>> after = new AtomicReference<>();
        Runnable task = decorator.decorate(() -> during.set(MDC.getCopyOfContextMap()));

        // when
        Thread thread = new Thread(() -> {
            task.run();
            after.set(MDC.getCopyOfContextMap());
        });
        thread.start();
        thread.join();

        // then
        assertThat(during.get()).containsEntry(MdcLoggingFilter.TRACE_ID, "3f9a1c2b")
                .containsEntry(MdcLoggingFilter.USER_ID, "7");
        assertThat(after.get()).isNullOrEmpty();
    }

    @Test
    @DisplayName("호출한 스레드에서 바로 돌아도 원래 요청의 MDC를 지우지 않는다")
    void 같은_스레드면_MDC_유지() {
        // given
        MDC.put(MdcLoggingFilter.TRACE_ID, "3f9a1c2b");
        Runnable task = MdcTaskDecorator.wrap(() -> MDC.put("temp", "x"));

        // when
        task.run();

        // then
        assertThat(MDC.getCopyOfContextMap()).containsEntry(MdcLoggingFilter.TRACE_ID, "3f9a1c2b")
                .doesNotContainKey("temp");
    }
}
