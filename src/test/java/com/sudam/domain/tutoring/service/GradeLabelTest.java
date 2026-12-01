package com.sudam.domain.tutoring.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@DisplayName("GradeLabel 현재 학년 · 학년 라벨")
class GradeLabelTest {

    @Test
    @DisplayName("저장한 학년도와 같은 학년도면 학년이 그대로다")
    void 같은_학년도면_그대로() {
        assertThat(GradeLabel.currentLevel(10, 2026, LocalDate.of(2026, 12, 1))).isEqualTo(10);
    }

    @Test
    @DisplayName("3월에 새 학년도가 시작되면 한 학년 오른다")
    void 새_학년도면_한_학년_오름() {
        assertThat(GradeLabel.currentLevel(6, 2026, LocalDate.of(2027, 3, 1))).isEqualTo(7);
    }

    @Test
    @DisplayName("1 · 2월은 전년도 학년도라 아직 오르지 않는다")
    void 일이월은_전년도_학년도() {
        assertThat(GradeLabel.currentLevel(6, 2026, LocalDate.of(2027, 2, 28))).isEqualTo(6);
    }

    @Test
    @DisplayName("고3을 넘기면 12에 멈추지 않고 13 이상이 된다 (라벨 '졸업')")
    void 고3을_넘기면_13_이상() {
        assertThat(GradeLabel.currentLevel(10, 2026, LocalDate.of(2029, 3, 1))).isEqualTo(13);
    }

    @Test
    @DisplayName("기타(0)는 해가 바뀌어도 0이다")
    void 기타는_계속_0() {
        assertThat(GradeLabel.currentLevel(0, 2025, LocalDate.of(2027, 3, 1))).isZero();
    }

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource({"1, 초1", "6, 초6", "7, 중1", "9, 중3", "10, 고1", "12, 고3", "13, 졸업", "15, 졸업"})
    @DisplayName("학년 라벨: 초 · 중 · 고, 고3을 넘기면 졸업")
    void 학년_라벨(int level, String expected) {
        assertThat(GradeLabel.label(level, null)).isEqualTo(expected);
    }

    @Test
    @DisplayName("기타(0)는 직접 입력한 학년을 보여 준다")
    void 기타는_직접_입력값() {
        assertThat(GradeLabel.label(0, "재수생")).isEqualTo("재수생");
    }
}
