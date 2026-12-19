package com.sudam.domain.intro.service;

import com.sudam.domain.user.enums.Subject;
import com.sudam.global.reference.GradeBand;
import com.sudam.global.reference.Reference;
import com.sudam.global.reference.ReferenceCsv;
import com.sudam.global.reference.ReferenceSubject;

import java.util.List;
import java.util.Set;

/**
 * 인기 선생님 소개서 사례 한 건 (사례 DB 'reference/intro-references.csv', 공개 레포라 일반화한 칸만 둔다).
 * 프롬프트에는 구성 순서와 강조한 강점만 넣는다 (기획 'AI 프롬프트 기준'). 나머지 칸은 통계 · 확인용이다.
 *
 * @param subjectText   과목 원문 ('수학 (물리 병행)')
 * @param gradeText     대상 학년 원문 ('중등~고등')
 * @param structure     구성 순서
 * @param strengths     강조한 강점
 * @param teachingStyle 수업 방식
 * @param consultGuide  상담 안내 여부
 * @param length        글 길이 ('장문 (약 2,300자)')
 */
public record IntroReference(
        int order,
        Subject subject,
        Set<GradeBand> bands,
        String subjectText,
        String gradeText,
        String structure,
        String strengths,
        String teachingStyle,
        String consultGuide,
        String length
) implements Reference {

    /** 순번, 과목, 대상 학년, 구성 순서, 강조한 강점, 수업 방식, 상담 안내 여부, 글 길이 */
    static final int COLUMN_COUNT = 8;

    public IntroReference {
        bands = Set.copyOf(bands);
    }

    static IntroReference from(int order, List<String> row) {
        return new IntroReference(order, ReferenceSubject.normalize(row.get(1)), GradeBand.parse(row.get(2)),
                row.get(1), row.get(2), row.get(3), row.get(4), row.get(5), row.get(6), row.get(7));
    }

    @Override
    public boolean isInformative() {
        return !ReferenceCsv.isEmptyValue(structure) && !ReferenceCsv.isEmptyValue(strengths);
    }
}
