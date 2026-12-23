package com.sudam.domain.curriculum.service;

import com.sudam.domain.curriculum.dto.response.CurriculumResponse;
import com.sudam.domain.curriculum.entity.Curriculum;
import com.sudam.domain.curriculum.exception.CurriculumException;
import com.sudam.domain.curriculum.exception.code.CurriculumErrorCode;
import com.sudam.domain.curriculum.repository.CurriculumRepository;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.enums.TutoringStatus;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import com.sudam.domain.user.repository.TeacherProfileRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * 이미 과외 중인 학생의 커리큘럼을 그 과외에 확정 연결한다 (7.2.3).
 * 생성하자마자 연결하지 않는 이유: 연결하면 학부모 링크에 수업 계획서가 보이고 [다시 만들기]가 막힌다.
 * 선생님이 초안을 확인한 뒤 연결하게 한다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CurriculumTutoringLinkService {

    private final TeacherProfileRepository teacherProfileRepository;
    private final TutoringRepository tutoringRepository;
    private final CurriculumRepository curriculumRepository;
    private final CurriculumLinker curriculumLinker;
    private final CurriculumService curriculumService;
    private final Clock clock;

    /***
     * 함수 기능: 상담 학생을 저장할 때 정한 과외에 커리큘럼을 연결한다.
     *          잠금 순서는 과외 만들기와 같다 (프로필 → 상담 학생 → 커리큘럼 → 과외). 프로필을 먼저 잠가
     *          같은 과외에 커리큘럼 두 개를 동시에 연결해도 하나만 성공한다.
     * @return 연결한 커리큘럼 (readOnly=true)
     * @throws CurriculumException 없음 · 남의 것(404_1) · 연결할 수업 중 과외 없음(404_2) · 생성 중(409_1) ·
     *                             이미 연결한 커리큘럼(409_3) · 과외에 다른 커리큘럼이 있음(409_4)
     */
    @Transactional
    public CurriculumResponse link(Long teacherId, Long curriculumId) {
        LocalDateTime now = LocalDateTime.now(clock);
        teacherProfileRepository.findByIdForUpdate(teacherId);
        Curriculum curriculum = curriculumLinker.lockForExistingTutoring(teacherId, curriculumId, now);
        Tutoring tutoring = lockTarget(curriculum);
        if (curriculumRepository.findByTutoringId(tutoring.getId()).isPresent()) {
            throw new CurriculumException(CurriculumErrorCode.TUTORING_HAS_CURRICULUM);
        }
        curriculumLinker.link(curriculum, tutoring, now);
        log.info("[커리큘럼 과외 연결] curriculumId={}, tutoringId={}", curriculumId, tutoring.getId());
        return curriculumService.get(teacherId, curriculumId);
    }

    // 수업 종료와 겹치지 않게 과외 행을 잠근 뒤 수업 중인지 본다. 대상 과외는 저장할 때 내 과외인지 확인했다.
    private Tutoring lockTarget(Curriculum curriculum) {
        Tutoring target = curriculum.getConsultStudent().getTargetTutoring();
        if (target == null) {
            throw new CurriculumException(CurriculumErrorCode.TARGET_TUTORING_NOT_FOUND);
        }
        return tutoringRepository.findByIdForUpdate(target.getId())
                .filter(found -> !found.isDeleted() && found.getStatus() == TutoringStatus.ACTIVE)
                .orElseThrow(() -> new CurriculumException(CurriculumErrorCode.TARGET_TUTORING_NOT_FOUND));
    }
}
