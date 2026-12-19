package com.sudam.global.ai;

import com.sudam.global.ai.exception.AiException;
import com.sudam.global.logging.MdcTaskDecorator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/**
 * AI 초안 생성 뒤 서버 검사 → 어긋나면 한 번만 다시 생성 (사용자 결정 #175).
 * <ul>
 *   <li>첫 생성의 실패(AI503_1)는 그대로 던진다. 다시 생성의 실패 · 시간 초과는 첫 초안을 쓴다.</li>
 *   <li>전체 20초 안에 끝나도록, 첫 생성 뒤 남은 시간이 {@link #MIN_RETRY_BUDGET}보다 적으면 다시 생성하지 않고,
 *       다시 생성도 남은 시간까지만 기다린다.</li>
 *   <li>두 번째도 어긋나면 repair(플랫폼 이름 · 이모지 지움 등)를 거친 초안을 쓰고 warn 로그만 남긴다. 실패로 만들지 않는다.</li>
 * </ul>
 * 호출하는 서비스는 트랜잭션 밖에서 부른다 (시작 → AI(+다시 생성) → 끝 구조 유지).
 */
@Slf4j
@Component
public class AiRetry implements DisposableBean {

    static final Duration TOTAL_BUDGET = Duration.ofSeconds(20);
    static final Duration MIN_RETRY_BUDGET = Duration.ofSeconds(6);

    private final Clock clock;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    // 다시 만들기 스레드의 로그(AI 호출 실패 등)도 원래 요청의 traceId · userId로 묶이게 MDC를 넘긴다.
    private final Executor mdcExecutor = task -> executor.execute(MdcTaskDecorator.wrap(task));

    public AiRetry(Clock clock) {
        this.clock = clock;
    }

    /***
     * 함수 기능: 생성 → 검사 → (필요하면) 다시 생성 1회 → 고침.
     * @param label   로그 이름 ('소개서')
     * @param attempt 이전 검사 문제 목록을 받아 AI를 부르고 해석한 초안을 돌려준다 (첫 번째는 빈 목록)
     * @param check   초안의 문제 목록 (비면 통과)
     * @param repair  두 번째도 어긋났을 때 서버가 고칠 수 있는 것만 고친다
     * @return 저장할 초안
     * @throws AiException 첫 생성이 실패한 경우
     */
    public <T> T generate(String label, Function<List<String>, T> attempt, Function<T, List<String>> check,
                          UnaryOperator<T> repair) {
        long startedAt = clock.millis();
        T draft = attempt.apply(List.of());
        List<String> problems = check.apply(draft);
        if (problems.isEmpty()) {
            return draft;
        }

        long remaining = TOTAL_BUDGET.toMillis() - (clock.millis() - startedAt);
        if (remaining < MIN_RETRY_BUDGET.toMillis()) {
            log.warn("[{} 생성] 검사 불통과, 남은 시간 {}ms라 다시 만들지 않음: {}", label, remaining, problems);
            return repair.apply(draft);
        }

        List<String> firstProblems = problems;
        CompletableFuture<T> retry = CompletableFuture.supplyAsync(() -> attempt.apply(firstProblems), mdcExecutor);
        try {
            T second = retry.get(remaining, TimeUnit.MILLISECONDS);
            List<String> secondProblems = check.apply(second);
            if (secondProblems.isEmpty()) {
                return second;
            }
            draft = second;
            problems = secondProblems;
        } catch (TimeoutException e) {
            retry.cancel(true);
            log.warn("[{} 생성] 다시 만들기가 시간 안에 끝나지 않아 첫 초안을 씀", label);
        } catch (ExecutionException e) {
            log.warn("[{} 생성] 다시 만들기 실패, 첫 초안을 씀: {}", label, e.getCause().toString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            retry.cancel(true);
        }
        log.warn("[{} 생성] 검사 불통과가 남아 고쳐서 저장: {}", label, problems);
        return repair.apply(draft);
    }

    @Override
    public void destroy() {
        executor.shutdownNow();
    }
}
