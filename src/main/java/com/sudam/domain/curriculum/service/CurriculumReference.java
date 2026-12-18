package com.sudam.domain.curriculum.service;

import com.sudam.domain.user.enums.Subject;
import com.sudam.global.reference.GradeBand;
import com.sudam.global.reference.Reference;
import com.sudam.global.reference.ReferenceCsv;
import com.sudam.global.reference.ReferenceSubject;

import java.util.List;
import java.util.Set;

/**
 * 인기 선생님 커리큘럼 사례 한 건 (사례 DB 'reference/curriculum-references.csv', 공개 레포라 일반화한 칸만 둔다).
 * 교재는 이름만 담는다. 교재 내용 · 목차는 저작권 때문에 다루지 않는다 (11.4.1).
 *
 * @param subjectText 과목 원문
 * @param gradeText   학년 원문 ('중·고')
 * @param goal        목표
 * @param period      기간
 * @param stages      단계 구성 ('진단 → 개념 → …')
 * @param textbooks   사용 교재 ('쎈 / 개념원리')
 * @param lesson      1회 수업 구성
 */
public record CurriculumReference(
        int order,
        Subject subject,
        Set<GradeBand> bands,
        String subjectText,
        String gradeText,
        String goal,
        String period,
        String stages,
        String textbooks,
        String lesson
) implements Reference {

    /** 순번, 과목, 학년, 목표, 기간, 단계 구성, 사용 교재, 1회 수업 구성 */
    static final int COLUMN_COUNT = 8;

    public CurriculumReference {
        bands = Set.copyOf(bands);
    }

    static CurriculumReference from(int order, List<String> row) {
        return new CurriculumReference(order, ReferenceSubject.normalize(row.get(1)), GradeBand.parse(row.get(2)),
                row.get(1), row.get(2), row.get(3), row.get(4), row.get(5), row.get(6), row.get(7));
    }

    @Override
    public boolean isInformative() {
        return !ReferenceCsv.isEmptyValue(stages);
    }
}
