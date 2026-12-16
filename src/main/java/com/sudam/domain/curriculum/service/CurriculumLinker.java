package com.sudam.domain.curriculum.service;

import com.sudam.domain.consult.entity.ConsultStudent;
import com.sudam.domain.consult.repository.ConsultStudentRepository;
import com.sudam.domain.curriculum.entity.Curriculum;
import com.sudam.domain.curriculum.exception.CurriculumException;
import com.sudam.domain.curriculum.exception.code.CurriculumErrorCode;
import com.sudam.domain.curriculum.repository.CurriculumRepository;
import com.sudam.domain.tutoring.entity.Tutoring;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 커리큘럼으로 과외 만들기(11.4.3)의 커리큘럼 쪽 일. 과외 만들기 트랜잭션 안에서만 부른다 (MANDATORY).
 * 잠금 순서는 프로필(과외 만들기가 먼저 잠금) → 상담 학생 → 커리큘럼이다. 커리큘럼 생성(상담 학생 잠금 · 프로필 → 커리큘럼)과
 * 같은 방향이라 서로 기다리다 멈추지 않는다.
 */
@Component
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class CurriculumLinker {

    private final CurriculumRepository curriculumRepository;
    private final ConsultStudentRepository consultStudentRepository;

    /***
     * 함수 기능: 과외에 연결할 커리큘럼을 잠그고 확인한다. 과외를 저장하기 전에 부른다.
     * @param teacherId 과외를 만드는 선생님
     * @param curriculumId 요청의 커리큘럼
     * @param now 지금 (생성 중 판단)
     * @return 잠근 커리큘럼 (상담 학생도 잠겨 있다)
     * @throws CurriculumException 없음 · 남의 것 · 생성 전(404_1) · 이미 과외로 만듦(409_3) · 생성 중(409_1)
     */
    public Curriculum lockForTutoring(Long teacherId, Long curriculumId, LocalDateTime now) {
        Long consultStudentId = curriculumRepository.findById(curriculumId)
                .filter(found -> isUsable(found, teacherId))
                .map(found -> found.getConsultStudent().getId())
                .orElseThrow(() -> new CurriculumException(CurriculumErrorCode.CURRICULUM_NOT_FOUND));
        consultStudentRepository.findByIdForUpdate(consultStudentId);
        Curriculum curriculum = curriculumRepository.findByIdForUpdate(curriculumId)
                .filter(found -> isUsable(found, teacherId))
                .orElseThrow(() -> new CurriculumException(CurriculumErrorCode.CURRICULUM_NOT_FOUND));
        if (curriculum.isLinkedToTutoring()) {
            throw new CurriculumException(CurriculumErrorCode.ALREADY_HANDED_OFF);
        }
        if (curriculum.isGenerating(now)) {
            throw new CurriculumException(CurriculumErrorCode.GENERATING);
        }
        return curriculum;
    }

    /***
     * 함수 기능: 커리큘럼과 상담 학생에 방금 만든 과외를 연결한다. 이후 상담 학생 수정 · 커리큘럼 다시 만들기가 막힌다.
     */
    public void link(Curriculum curriculum, Tutoring tutoring, LocalDateTime now) {
        curriculum.linkTutoring(tutoring, now);
        ConsultStudent consultStudent = curriculum.getConsultStudent();
        consultStudent.linkTutoring(tutoring);
    }

    private static boolean isUsable(Curriculum curriculum, Long teacherId) {
        return curriculum.getDeletedAt() == null && curriculum.isGenerated()
                && curriculum.getTeacher().getId().equals(teacherId);
    }
}
