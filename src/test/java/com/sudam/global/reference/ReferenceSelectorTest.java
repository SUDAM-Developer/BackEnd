package com.sudam.global.reference;

import com.sudam.domain.user.enums.Subject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ReferenceSelector 참고 사례 고르기")
class ReferenceSelectorTest {

    private record Ref(int order, Subject subject, Set<GradeBand> bands, boolean isInformative) implements Reference {
    }

    private static final List<Ref> REFERENCES = List.of(
            new Ref(0, Subject.MATH, Set.of(GradeBand.HIGH), true),
            new Ref(1, Subject.MATH, Set.of(GradeBand.MIDDLE), false),
            new Ref(2, Subject.MATH, Set.of(GradeBand.MIDDLE, GradeBand.HIGH), true),
            new Ref(3, Subject.ENGLISH, Set.of(GradeBand.MIDDLE), true),
            new Ref(4, Subject.MATH, Set.of(GradeBand.MIDDLE), true),
            new Ref(5, Subject.MATH, Set.of(GradeBand.MIDDLE), true),
            new Ref(6, Subject.ENGLISH, Set.of(GradeBand.MIDDLE), true),
            new Ref(7, Subject.KOREAN, Set.of(GradeBand.ELEMENTARY), true));

    @Test
    @DisplayName("과목 · 학년대가 같고 내용 있는 사례만 사례 순서대로 고른다")
    void 같은_과목_학년() {
        // when
        List<Ref> picked = ReferenceSelector.select(REFERENCES, Set.of(Subject.MATH), Set.of(GradeBand.MIDDLE), 3, 5);

        // then
        assertThat(picked).extracting(Ref::order).containsExactly(2, 4, 5);
    }

    @Test
    @DisplayName("최대 건수를 넘지 않고, 같은 입력이면 늘 같은 결과다")
    void 최대_결정적() {
        // when
        List<Ref> picked = ReferenceSelector.select(REFERENCES, Set.of(Subject.MATH), Set.of(GradeBand.MIDDLE), 1, 2);

        // then
        assertThat(picked).extracting(Ref::order).containsExactly(2, 4);
        assertThat(ReferenceSelector.select(REFERENCES, Set.of(Subject.MATH), Set.of(GradeBand.MIDDLE), 1, 2))
                .isEqualTo(picked);
    }

    @Test
    @DisplayName("맞는 사례가 최소 건수보다 적으면 다른 과목 · 학년으로 채우지 않고 빈 목록이다")
    void 최소_미만이면_없음() {
        // when & then
        assertThat(ReferenceSelector.select(REFERENCES, Set.of(Subject.MATH), Set.of(GradeBand.HIGH), 3, 5)).isEmpty();
        assertThat(ReferenceSelector.select(REFERENCES, Set.of(Subject.KOREAN), Set.of(GradeBand.ELEMENTARY), 3, 5)).isEmpty();
    }

    @Test
    @DisplayName("기타 과목이거나 학년대를 모르면 빈 목록이다")
    void 기타_학년없음() {
        // when & then
        assertThat(ReferenceSelector.select(REFERENCES, Set.of(Subject.OTHER), Set.of(GradeBand.MIDDLE), 1, 5)).isEmpty();
        assertThat(ReferenceSelector.select(REFERENCES, Set.of(Subject.MATH), Set.of(), 1, 5)).isEmpty();
    }

    @Test
    @DisplayName("학년대가 여러 개면 하나라도 겹치는 사례를 고른다")
    void 여러_학년대() {
        // when
        List<Ref> middle = ReferenceSelector.select(REFERENCES, Set.of(Subject.MATH), Set.of(GradeBand.MIDDLE), 1, 10);
        List<Ref> high = ReferenceSelector.select(REFERENCES, Set.of(Subject.MATH), Set.of(GradeBand.HIGH), 1, 10);
        List<Ref> both = ReferenceSelector.select(REFERENCES, Set.of(Subject.MATH),
                Set.of(GradeBand.MIDDLE, GradeBand.HIGH), 1, 10);

        // then
        assertThat(both).containsAll(middle).containsAll(high).doesNotHaveDuplicates();
        assertThat(both.size()).isGreaterThan(middle.size());
    }

    @Test
    @DisplayName("여러 과목이면 과목 순서대로 한 건씩 번갈아 고른다")
    void 여러_과목_번갈아() {
        // when
        List<Ref> picked = ReferenceSelector.select(REFERENCES, Set.of(Subject.MATH, Subject.ENGLISH),
                Set.of(GradeBand.MIDDLE), 3, 4);

        // then
        assertThat(picked).extracting(Ref::order).containsExactly(3, 2, 6, 4);
    }
}
