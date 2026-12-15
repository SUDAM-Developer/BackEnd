package com.sudam.domain.consult.service;

import com.sudam.domain.consult.enums.FrequencyChoice;
import com.sudam.domain.consult.enums.PeriodChoice;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ConsultPlanCalculator 기간 · 수업 횟수 계산")
class ConsultPlanCalculatorTest {

    @Test
    @DisplayName("칩은 정해진 주 수 · 횟수다 (1개월 4 · 3개월 12 · 6개월 24 · 1년 48, 주 1~3회)")
    void 칩() {
        assertThat(ConsultPlanCalculator.periodWeeks(PeriodChoice.M1, null)).isEqualTo(4);
        assertThat(ConsultPlanCalculator.periodWeeks(PeriodChoice.M3, "무시")).isEqualTo(12);
        assertThat(ConsultPlanCalculator.periodWeeks(PeriodChoice.M6, null)).isEqualTo(24);
        assertThat(ConsultPlanCalculator.periodWeeks(PeriodChoice.Y1, null)).isEqualTo(48);
        assertThat(ConsultPlanCalculator.lessonsPerWeek(FrequencyChoice.W1, null)).isEqualTo(1);
        assertThat(ConsultPlanCalculator.lessonsPerWeek(FrequencyChoice.W3, null)).isEqualTo(3);
    }

    @ParameterizedTest(name = "기타 기간 ''{0}'' → {1}주")
    @CsvSource(nullValues = "null", value = {
            "2개월, 8",
            "10주, 10",
            "2년, 96",
            "두 달, 12",
            "4 달, 16",
            "겨울방학 동안, 12",
            "3년, 12",
            "0주, 12",
            "99999999개월, 12",
            "null, 12",
    })
    @DisplayName("기타 기간은 숫자와 단위를 읽고, 못 읽거나 1~96주 밖이면 12주다")
    void 기타_기간(String other, int weeks) {
        assertThat(ConsultPlanCalculator.periodWeeks(PeriodChoice.OTHER, other)).isEqualTo(weeks);
    }

    @ParameterizedTest(name = "기타 횟수 ''{0}'' → 주 {1}회")
    @CsvSource(nullValues = "null", value = {
            "주 4회, 4",
            "매주 5번, 5",
            "주 8회, 2",
            "격주, 2",
            "null, 2",
    })
    @DisplayName("기타 횟수는 처음 나오는 숫자를 읽고, 못 읽거나 1~7 밖이면 주 2회다")
    void 기타_횟수(String other, int lessons) {
        assertThat(ConsultPlanCalculator.lessonsPerWeek(FrequencyChoice.OTHER, other)).isEqualTo(lessons);
    }

    @Test
    @DisplayName("저장한 라벨에서 칩을 되돌리고, 칩 이름이 아니면 기타다")
    void 라벨_되돌리기() {
        assertThat(PeriodChoice.fromLabel("3개월")).isEqualTo(PeriodChoice.M3);
        assertThat(PeriodChoice.fromLabel("2개월")).isEqualTo(PeriodChoice.OTHER);
        assertThat(PeriodChoice.fromLabel("기타")).isEqualTo(PeriodChoice.OTHER);
        assertThat(FrequencyChoice.fromLabel("주 2회")).isEqualTo(FrequencyChoice.W2);
        assertThat(FrequencyChoice.fromLabel("주 4회")).isEqualTo(FrequencyChoice.OTHER);
    }
}
