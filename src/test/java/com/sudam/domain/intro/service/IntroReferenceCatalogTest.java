package com.sudam.domain.intro.service;

import com.sudam.domain.intro.IntroFixtures;
import com.sudam.domain.user.enums.Subject;
import com.sudam.global.reference.GradeBand;
import com.sudam.global.reference.ReferenceCsv;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.io.ClassPathResource;

import java.util.List;
import java.util.Properties;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("IntroReferenceCatalog 인기 선생님 소개서 사례 DB")
class IntroReferenceCatalogTest {

    // 실제 classpath 사례 DB를 한 번만 읽는다 (500건).
    private static final IntroReferenceCatalog CATALOG = new IntroReferenceCatalog();

    @Test
    @DisplayName("사례 DB 500건을 모두 읽는다 (화면의 '인기 선생님 소개서 500건')")
    void 건수_500() {
        // when & then
        assertThat(CATALOG.size()).isEqualTo(500);
    }

    @Test
    @DisplayName("설정 대체값 sudam.intro.reference-count는 사례 DB 건수와 같다")
    void 설정_대체값과_건수_일치() {
        // given
        YamlPropertiesFactoryBean yaml = new YamlPropertiesFactoryBean();
        yaml.setResources(new ClassPathResource("application.yaml"));
        Properties properties = yaml.getObject();

        // when & then
        assertThat(properties).isNotNull();
        assertThat(properties.getProperty("sudam.intro.reference-count")).isEqualTo(String.valueOf(CATALOG.size()));
    }

    @Test
    @DisplayName("과목과 가르칠 학생(고등)이 같은 사례를 3~5건, 늘 같은 순서로 고른다")
    void 과목_학년대_선택() {
        // given (IntroFixtures: 가르칠 학생 = 고등)
        IntroPromptInput input = new IntroPromptInput(Set.of(Subject.MATH), null, "공대", IntroFixtures.inputs(), null);

        // when
        List<IntroReference> picked = CATALOG.select(input);

        // then
        assertThat(picked).hasSizeBetween(3, 5);
        assertThat(picked).allSatisfy(ref -> {
            assertThat(ref.subject()).isEqualTo(Subject.MATH);
            assertThat(ref.bands()).contains(GradeBand.HIGH);
            assertThat(ref.isInformative()).isTrue();
        });
        assertThat(CATALOG.select(input)).isEqualTo(picked);
    }

    @Test
    @DisplayName("기타 과목이면 다른 과목으로 채우지 않고 사례 없이 간다")
    void 기타_과목_사례_없음() {
        // given
        IntroPromptInput input = new IntroPromptInput(Set.of(Subject.OTHER), "코딩", "공대", IntroFixtures.inputs(),
                null);

        // when & then
        assertThat(CATALOG.select(input)).isEmpty();
    }

    @Test
    @DisplayName("작은 CSV: 과목 · 학년 글을 코드로 바꾸고, 칸이 모자란 줄은 건너뛴다")
    void 작은_CSV() {
        // given
        List<List<String>> rows = ReferenceCsv.rows("""
                순번,과목,대상 학년,구성 순서,강조한 강점,수업 방식,상담 안내 여부,글 길이
                1,"수학 (물리 병행)","고등 중심 (내신·정시), 중등 일부",① 학력 ② 수업,설명,개념 → 문제,있음,장문
                깨진,줄
                2,수학,고등,① 인사,질문형,문제,있음,중문
                3,수학,고1~고3,① 대상,관리,개념,없음,단문
                """, IntroReference.COLUMN_COUNT, "test");

        // when
        IntroReferenceCatalog catalog = new IntroReferenceCatalog(rows);

        // then
        assertThat(catalog.size()).isEqualTo(3);
        IntroReference ref = catalog.select(new IntroPromptInput(Set.of(Subject.MATH), null, null,
                IntroFixtures.inputs(), null)).get(0);
        assertThat(ref.subject()).isEqualTo(Subject.MATH);
        assertThat(ref.bands()).containsExactlyInAnyOrder(GradeBand.MIDDLE, GradeBand.HIGH);
        assertThat(ref.gradeText()).isEqualTo("고등 중심 (내신·정시), 중등 일부");
    }
}
