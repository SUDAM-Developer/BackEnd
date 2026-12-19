package com.sudam.global.reference;

import com.sudam.domain.user.enums.Subject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ReferenceSubject 사례 과목 글 → 과목 코드")
class ReferenceSubjectTest {

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource(delimiter = '|', value = {
            "수학 (물리 병행)|MATH",
            "수학 + 과학|MATH",
            "국어(내신·수능)|KOREAN",
            "영어회화|ENGLISH",
            "생명과학1·수학|SCIENCE",
            "생활과윤리|SOCIAL",
            "코딩|OTHER",
    })
    @DisplayName("앞에 쓴 과목을 대표로 보고, 못 읽으면 기타")
    void 과목_정규화(String subjectText, Subject expected) {
        // when & then
        assertThat(ReferenceSubject.normalize(subjectText)).isEqualTo(expected);
    }
}
