package com.sudam.global.reference;

import com.sudam.domain.user.enums.Subject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * 프롬프트에 붙일 참고 사례를 고른다 (기획 'AI 프롬프트 기준': 과목과 학년이 같은 사례 3~5건).
 * <ul>
 *   <li>과목 코드가 같고 학년대가 겹치며 내용이 있는 사례만 본다. 다른 과목 · 다른 학년으로 채우지 않는다.</li>
 *   <li>여러 과목이면 과목 순서대로 한 건씩 번갈아 고르고, 같은 과목 안에서는 사례 DB 순서를 따른다 (무작위 없음).</li>
 *   <li>맞는 사례가 min건보다 적으면 사례 없이 간다 (빈 목록). 몇 건만으로는 한 선생님 글을 베끼기 쉬워서다.</li>
 * </ul>
 */
public final class ReferenceSelector {

    private ReferenceSelector() {
    }

    /***
     * 함수 기능: 과목이 같고 학년대가 하나라도 겹치는 사례를 min~max건 고른다.
     * @param references 사례 전체
     * @param subjects   선생님 · 학생 과목 (기타는 무시)
     * @param bands      학생 학년대 (비면 고르지 않음)
     * @param min        이보다 적게 맞으면 빈 목록
     * @param max        최대 건수
     * @return 고른 사례 (고른 순서)
     */
    public static <T extends Reference> List<T> select(List<T> references, Set<Subject> subjects, Set<GradeBand> bands,
                                                       int min, int max) {
        if (bands.isEmpty() || max <= 0) {
            return List.of();
        }
        List<List<T>> bySubject = new ArrayList<>();
        int total = 0;
        for (Subject subject : new TreeSet<>(subjects)) {
            if (subject == Subject.OTHER) {
                continue;
            }
            List<T> matched = references.stream()
                    .filter(ref -> ref.subject() == subject
                            && !Collections.disjoint(ref.bands(), bands) && ref.isInformative())
                    .sorted(Comparator.comparingInt(Reference::order))
                    .toList();
            bySubject.add(matched);
            total += matched.size();
        }
        if (total < min) {
            return List.of();
        }

        List<T> picked = new ArrayList<>();
        for (int round = 0; picked.size() < max && picked.size() < total; round++) {
            for (List<T> list : bySubject) {
                if (round < list.size() && picked.size() < max) {
                    picked.add(list.get(round));
                }
            }
        }
        return List.copyOf(picked);
    }
}
