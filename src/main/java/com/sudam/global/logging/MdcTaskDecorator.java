package com.sudam.global.logging;

import org.slf4j.MDC;
import org.springframework.core.task.TaskDecorator;
import org.springframework.stereotype.Component;

import java.util.Map;

// 다른 스레드로 넘어가는 작업에 요청 스레드의 MDC(traceId · userId)를 복사해, 비동기 로그도 원래 요청으로 묶이게 한다.
// TaskDecorator 빈이라 Spring Boot가 @Async 실행기(applicationTaskExecutor)에 자동으로 적용한다.
@Component
public class MdcTaskDecorator implements TaskDecorator {

    @Override
    public Runnable decorate(Runnable task) {
        return wrap(task);
    }

    // @Async 실행기를 쓰지 않는 곳(AiRetry의 가상 스레드 실행기)도 같은 방식으로 감싸려고 static으로 둔다.
    public static Runnable wrap(Runnable task) {
        Map<String, String> context = MDC.getCopyOfContextMap();
        return () -> {
            // 실행 스레드에 원래 있던 값을 되돌려 놓는다. 호출한 스레드에서 바로 돌더라도 요청 MDC를 지우지 않기 위함이다.
            Map<String, String> previous = MDC.getCopyOfContextMap();
            setOrClear(context);
            try {
                task.run();
            } finally {
                setOrClear(previous);
            }
        };
    }

    private static void setOrClear(Map<String, String> context) {
        if (context == null) {
            MDC.clear();
        } else {
            MDC.setContextMap(context);
        }
    }
}
