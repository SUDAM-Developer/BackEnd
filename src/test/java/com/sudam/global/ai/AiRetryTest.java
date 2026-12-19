package com.sudam.global.ai;

import com.sudam.global.ai.exception.AiException;
import com.sudam.global.ai.exception.code.AiErrorCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("AiRetry 생성 뒤 검사와 다시 생성 1회")
class AiRetryTest {

    /** AI 호출마다 정해 둔 시간만큼 흐르는 시계. */
    private static final class StepClock extends Clock {
        private Instant now = Instant.parse("2026-12-18T00:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private final StepClock clock = new StepClock();
    private final AiRetry retry = new AiRetry(clock);
    private final List<List<String>> calls = new ArrayList<>();

    @AfterEach
    void tearDown() {
        retry.destroy();
    }

    private String attempt(List<String> problems, String answer, Duration took) {
        calls.add(problems);
        clock.advance(took);
        return answer;
    }

    private static List<String> check(String draft) {
        return draft.contains("나쁨") ? List.of("나쁨 포함") : List.of();
    }

    @Test
    @DisplayName("검사를 통과하면 한 번만 부른다")
    void 통과() {
        // when
        String result = retry.generate("테스트", problems -> attempt(problems, "좋음", Duration.ofSeconds(2)),
                AiRetryTest::check, draft -> draft + " 고침");

        // then
        assertThat(result).isEqualTo("좋음");
        assertThat(calls).containsExactly(List.of());
    }

    @Test
    @DisplayName("어긋나면 문제 목록을 넘겨 한 번 다시 만들고, 통과한 두 번째 초안을 쓴다")
    void 다시_생성_통과() {
        // when
        String result = retry.generate("테스트",
                problems -> attempt(problems, calls.isEmpty() ? "나쁨" : "좋음", Duration.ofSeconds(2)),
                AiRetryTest::check, draft -> draft + " 고침");

        // then
        assertThat(result).isEqualTo("좋음");
        assertThat(calls).containsExactly(List.of(), List.of("나쁨 포함"));
    }

    @Test
    @DisplayName("두 번째도 어긋나면 실패가 아니라 고친 초안을 쓴다")
    void 두번째도_불통과() {
        // when
        String result = retry.generate("테스트", problems -> attempt(problems, "나쁨" + calls.size(),
                Duration.ofSeconds(2)), AiRetryTest::check, draft -> draft + " 고침");

        // then
        assertThat(result).isEqualTo("나쁨1 고침");
        assertThat(calls).hasSize(2);
    }

    @Test
    @DisplayName("첫 생성에 시간이 많이 걸려 남은 시간이 모자라면 다시 만들지 않고 고친 첫 초안을 쓴다")
    void 시간_부족() {
        // when
        String result = retry.generate("테스트", problems -> attempt(problems, "나쁨", Duration.ofSeconds(15)),
                AiRetryTest::check, draft -> draft + " 고침");

        // then
        assertThat(result).isEqualTo("나쁨 고침");
        assertThat(calls).hasSize(1);
    }

    @Test
    @DisplayName("다시 만들기가 실패하면 고친 첫 초안을 쓰고, 첫 생성 실패는 그대로 던진다")
    void 실패() {
        // when
        String result = retry.generate("테스트", problems -> {
            if (!calls.isEmpty()) {
                throw new AiException(AiErrorCode.AI_CALL_FAILED);
            }
            return attempt(problems, "나쁨", Duration.ofSeconds(1));
        }, AiRetryTest::check, draft -> draft + " 고침");

        // then
        assertThat(result).isEqualTo("나쁨 고침");
        assertThatThrownBy(() -> retry.generate("테스트", problems -> {
            throw new AiException(AiErrorCode.AI_CALL_FAILED);
        }, AiRetryTest::check, draft -> draft)).isInstanceOf(AiException.class);
    }
}
