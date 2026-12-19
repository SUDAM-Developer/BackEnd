package com.sudam.domain.tutoring.service;

import com.sudam.domain.cycle.entity.Cycle;
import com.sudam.domain.cycle.enums.CycleStatus;
import com.sudam.domain.cycle.repository.CycleRepository;
import com.sudam.domain.invoice.entity.Invoice;
import com.sudam.domain.tutoring.dto.response.TuitionChangeResponse;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringPolicies;
import com.sudam.domain.tutoring.entity.TutoringPolicy;
import com.sudam.domain.tutoring.enums.TutoringStatus;
import com.sudam.domain.tutoring.exception.TutoringException;
import com.sudam.domain.tutoring.exception.code.TutoringErrorCode;
import com.sudam.domain.tutoring.repository.TutoringPolicyRepository;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import com.sudam.global.exception.ProjectException;
import com.sudam.global.exception.code.GeneralErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * 수업료 바꾸기 (2.5.1 · 7.2.1). 지금 사이클 정산은 그대로 두고 다음 사이클부터 새 금액이 적용되도록 정책 이력 행을 남긴다.
 * 선불의 다음 사이클 청구는 정산 때 새 사이클 정책으로 만들어지므로 여기서 청구를 건드리지 않는다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TutoringPolicyService {

    private final TutoringRepository tutoringRepository;
    private final TutoringPolicyRepository tutoringPolicyRepository;
    private final CycleRepository cycleRepository;
    private final NextCycleStartFinder nextCycleStartFinder;

    /***
     * 함수 기능: 다음 사이클부터 적용할 수업료를 저장한다. 이미 예정 행이 있으면 그 행을 덮어쓴다 ('예정 이력 1줄').
     * @throws TutoringException 과외 없음(404_2) · 지금과 같은 금액(400_7) · 종료(409_2)
     */
    @Transactional
    public TuitionChangeResponse changeTuition(Long teacherId, Long tutoringId, int tuitionFee) {
        // 정산 실행 · 수업 종료와 한 줄로 세운다 (사이클을 바꾸는 쪽은 과외 행을 먼저 잠근다).
        Tutoring tutoring = tutoringRepository.findByIdForUpdate(tutoringId)
                .filter(found -> !found.isDeleted() && found.getTeacher().getId().equals(teacherId))
                .orElseThrow(() -> new TutoringException(TutoringErrorCode.TUTORING_NOT_FOUND));
        if (tutoring.getStatus() == TutoringStatus.ENDED) {
            throw new TutoringException(TutoringErrorCode.TUTORING_ENDED);
        }

        Cycle current = cycleRepository.findByTutoringIdAndStatus(tutoringId, CycleStatus.IN_PROGRESS)
                .orElseThrow(() -> new ProjectException(GeneralErrorCode.INTERNAL_SERVER_ERROR));
        List<TutoringPolicy> policies = tutoringPolicyRepository.findAllByTutoringId(tutoringId);
        TutoringPolicy currentPolicy = TutoringPolicies.applicableTo(policies, current.getCycleNo())
                .orElseThrow(() -> new ProjectException(GeneralErrorCode.INTERNAL_SERVER_ERROR));
        if (currentPolicy.getTuitionFee() == tuitionFee) {
            throw new TutoringException(TutoringErrorCode.SAME_TUITION_FEE);
        }

        int nextCycleNo = current.getCycleNo() + 1;
        Optional<TutoringPolicy> scheduled = policies.stream()
                .filter(policy -> policy.getEffectiveCycleNo() == nextCycleNo)
                .reduce((first, second) -> second);
        TutoringPolicy saved;
        if (scheduled.isPresent()) {
            saved = scheduled.get();
            saved.changeScheduledFee(tuitionFee);
        } else {
            saved = tutoringPolicyRepository.save(TutoringPolicy.scheduleFrom(currentPolicy, nextCycleNo, tuitionFee));
        }

        log.info("[교육비 변경 예약] tutoringId={}, policyId={}, fromCycleNo={}, tuitionFee={}",
                tutoringId, saved.getId(), nextCycleNo, tuitionFee);
        return new TuitionChangeResponse(saved.getId(), nextCycleNo, nextCycleStartFinder.find(tutoring).orElse(null),
                tuitionFee, currentPolicy.getTuitionFee(), Invoice.unitPriceOf(saved), scheduled.isPresent());
    }
}
