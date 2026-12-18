package com.sudam.global.reference;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("GradeBand 학년 글 → 학년대")
class GradeBandTest {

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource(delimiter = '|', value = {
            "중2|MIDDLE",
            "고등|HIGH",
            "고3·N수|HIGH",
            "중등~고등|MIDDLE HIGH",
            "초~고|ELEMENTARY MIDDLE HIGH",
            "초등 고학년~중등|ELEMENTARY MIDDLE",
            "중학생 중심(초등 가능)|MIDDLE",
            "유아~성인|ELEMENTARY MIDDLE HIGH",
            "초·중|ELEMENTARY MIDDLE",
            "성인|''",
    })
    @DisplayName("범위('~')는 사이 학년대를 채우고, '고학년' · '중심' 같은 낱말은 학년대로 읽지 않는다")
    void 학년대_읽기(String text, String expected) {
        // given
        Set<GradeBand> bands = expected.isBlank() ? EnumSet.noneOf(GradeBand.class)
                : Arrays.stream(expected.split(" ")).map(GradeBand::valueOf).collect(Collectors.toSet());

        // when & then
        assertThat(GradeBand.parse(text)).isEqualTo(bands);
    }
}
