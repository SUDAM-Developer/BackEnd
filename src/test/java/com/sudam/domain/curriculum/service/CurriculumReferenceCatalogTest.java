package com.sudam.domain.curriculum.service;

import com.sudam.domain.consult.enums.ConsultGoal;
import com.sudam.domain.curriculum.CurriculumFixtures;
import com.sudam.domain.user.enums.Subject;
import com.sudam.global.reference.GradeBand;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("CurriculumReferenceCatalog 인기 선생님 커리큘럼 사례 DB")
class CurriculumReferenceCatalogTest {

    private static final CurriculumReferenceCatalog CATALOG = new CurriculumReferenceCatalog();

    @Test
    @DisplayName("사례 DB 500건을 모두 읽는다")
    void 건수_500() {
        // when & then
        assertThat(CATALOG.size()).isEqualTo(500);
    }

    @Test
    @DisplayName("과목 · 학년대(중2 → 중)가 같고 단계 구성이 있는 사례 3건을 늘 같은 순서로 고른다")
    void 과목_학년대_선택() {
        // given (CurriculumFixtures: 중2 · 수학)
        CurriculumInput input = CurriculumFixtures.input(null);

        // when
        List<CurriculumReference> picked = CATALOG.select(input);

        // then
        assertThat(picked).hasSize(3);
        assertThat(picked).allSatisfy(ref -> {
            assertThat(ref.subject()).isEqualTo(Subject.MATH);
            assertThat(ref.bands()).contains(GradeBand.MIDDLE);
            assertThat(ref.isInformative()).isTrue();
        });
        assertThat(CATALOG.select(input)).isEqualTo(picked);
    }

    @Test
    @DisplayName("국어 학생이면 국어 사례만 고른다")
    void 국어_선택() {
        // given
        CurriculumInput input = new CurriculumInput("김하린", "고1", Subject.KOREAN, "국어", "중위권",
                ConsultGoal.SCHOOL_EXAM, "내신 대비", null, 12, 2, null);

        // when & then
        assertThat(CATALOG.select(input)).hasSize(3)
                .allSatisfy(ref -> assertThat(ref.subject()).isEqualTo(Subject.KOREAN));
    }

    @Test
    @DisplayName("교재 후보는 사례 DB에서 많이 쓰인 순이고, '자체 교재' · '프린트' 같은 말은 빠진다")
    void 교재_후보() {
        // given
        CurriculumReferenceCatalog catalog = new CurriculumReferenceCatalog(List.of(
                List.of("1", "수학", "중등", "—", "—", "개념 → 유형", "쎈 / 개념원리 / 자체 프린트", "—"),
                List.of("2", "수학", "중등", "—", "—", "개념 → 유형", "쎈, 블랙라벨(심화)", "—"),
                List.of("3", "영어", "중등", "—", "—", "독해", "천일문", "—")));

        // when & then
        assertThat(catalog.textbookCandidates(Subject.MATH)).containsExactly("쎈", "개념원리", "블랙라벨");
        assertThat(catalog.textbookCandidates(Subject.SOCIAL)).isEmpty();
        assertThat(CATALOG.textbookCandidates(Subject.MATH)).contains("쎈", "개념원리").hasSizeLessThanOrEqualTo(10);
    }

    @Test
    @DisplayName("허용 목록 검사: 학년 표시 · 공백을 빼고 비교하고, 사례 교재 · 기본표 밖이면 거절한다")
    void 교재_허용() {
        // given
        CurriculumReferenceCatalog catalog = new CurriculumReferenceCatalog(List.of(
                List.of("1", "수학", "중등", "—", "—", "개념", "블랙라벨", "—")));
        CurriculumPlan.Textbooks defaults = CurriculumFixtures.plan().defaultTextbooks();

        // when & then
        assertThat(catalog.isAllowedTextbook(Subject.MATH, "블랙라벨 중2", defaults)).isTrue();
        assertThat(catalog.isAllowedTextbook(Subject.MATH, "쎈 중2", defaults)).isTrue();
        assertThat(catalog.isAllowedTextbook(Subject.MATH, "지어낸 수학책", defaults)).isFalse();
        assertThat(catalog.isAllowedTextbook(Subject.ENGLISH, "블랙라벨", defaults)).isFalse();
    }
}
