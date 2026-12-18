package com.sudam.domain.intro.service;

import com.sudam.domain.intro.dto.IntroChoice;
import com.sudam.domain.intro.enums.IntroTargetLevel;
import com.sudam.global.reference.GradeBand;
import com.sudam.global.reference.ReferenceCsv;
import com.sudam.global.reference.ReferenceSelector;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

/**
 * 인기 선생님 소개서 사례 DB (11.2.2). 기동 때 classpath CSV를 한 번 읽어 메모리에 둔다 (500건, 수백 KB).
 * 생성할 때 과목 · 가르칠 학생이 같은 사례 3~5건을 골라 프롬프트에 '참고 사례'로 붙이고, 건수는 화면의 'N건'으로 쓴다.
 */
@Slf4j
@Component
public class IntroReferenceCatalog {

    static final String PATH = "reference/intro-references.csv";
    static final int PROMPT_MIN = 3;
    static final int PROMPT_MAX = 5;

    private final List<IntroReference> references;

    public IntroReferenceCatalog() {
        this(ReferenceCsv.load(PATH, IntroReference.COLUMN_COUNT));
        log.info("[사례 DB] 소개서 사례 {}건을 읽음", references.size());
    }

    IntroReferenceCatalog(List<List<String>> rows) {
        this.references = IntStream.range(0, rows.size())
                .mapToObj(i -> IntroReference.from(i, rows.get(i)))
                .toList();
    }

    /** 읽은 사례 건수. 화면의 '인기 선생님 소개서 N건'. */
    public int size() {
        return references.size();
    }

    /***
     * 함수 기능: 과목과 가르칠 학생 학년대가 같은 사례를 3~5건 고른다. 3건 미만이면 빈 목록이다 ({@link ReferenceSelector}).
     * @param input 생성 시작 때 복사한 입력값
     */
    public List<IntroReference> select(IntroPromptInput input) {
        GradeBand band = bandOf(input.inputs().targetLevel()).orElse(null);
        return ReferenceSelector.select(references, input.subjects(), band, PROMPT_MIN, PROMPT_MAX);
    }

    // 가르칠 학생 칩 → 학년대. 기타는 직접 쓴 말('중3 · 고1')을 읽어 본다.
    static Optional<GradeBand> bandOf(IntroChoice<IntroTargetLevel> targetLevel) {
        if (targetLevel == null || targetLevel.code() == null) {
            return Optional.empty();
        }
        return switch (targetLevel.code()) {
            case ELEMENTARY -> Optional.of(GradeBand.ELEMENTARY);
            case MIDDLE -> Optional.of(GradeBand.MIDDLE);
            case HIGH -> Optional.of(GradeBand.HIGH);
            case OTHER -> GradeBand.parse(targetLevel.other()).stream().findFirst();
        };
    }
}
