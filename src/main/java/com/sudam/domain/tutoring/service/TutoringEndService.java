package com.sudam.domain.tutoring.service;

import java.util.List;
import com.sudam.domain.session.repository.SessionRepository;
import com.sudam.domain.cycle.entity.Cycle;
import com.sudam.domain.cycle.enums.CycleStatus;
import com.sudam.domain.cycle.repository.CycleRepository;
import com.sudam.domain.invoice.entity.Invoice;
import com.sudam.domain.invoice.entity.InvoiceSnapshot;
import com.sudam.domain.invoice.enums.AdjustedBy;
import com.sudam.domain.invoice.enums.InvoiceKind;
import com.sudam.domain.invoice.enums.InvoiceStatus;
import com.sudam.domain.invoice.repository.InvoiceRepository;
import com.sudam.domain.makeup.enums.MakeupRequestStatus;
import com.sudam.domain.makeup.repository.MakeupRequestRepository;
import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.repository.ParticipantRepository;
import com.sudam.domain.session.entity.SessionTimeChange;
import com.sudam.domain.session.enums.TimeChangeStatus;
import com.sudam.domain.session.repository.SessionTimeChangeRepository;
import com.sudam.domain.settlement.port.CycleSessionReader;
import com.sudam.domain.settlement.port.SettlementReportCreator;
import com.sudam.domain.tutoring.dto.response.TutoringEndResponse;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringPolicies;
import com.sudam.domain.tutoring.entity.TutoringPolicy;
import com.sudam.domain.tutoring.enums.PaymentTiming;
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

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Set;

/**
 * 수업 종료 (7.1.2). 한 트랜잭션에서 과외 행을 잠근 채로 이번 사이클을 정산 · 청구하고 과외를 종료한다.
 *
 * <p>앞으로의 수업(기능명세서 7.1.2 '앞으로의 수업 · 보강 요청 삭제'): 저장된 예정 회차(보강 예정 · 시간을 바꾼 회차)와
 * 그 회차를 가리키는 시간 바꾸기 이력 · 보강 요청을 FK 순서대로 지운다. 종료일 뒤의 계산 회차는 계산기가 만들지 않는다.
 * 종료한 과외는 {@code LessonCalendar.findLesson}이 회차를 찾지 않아 새 기록이 불가하다 (피그마 S13 '새 기록 불가').
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TutoringEndService {

    static final int LINK_VIEW_DAYS = 30;
    private static final String PREPAID_END_REASON = "수업 종료 · 진행한 %d회만 청구";
    private static final Set<MakeupRequestStatus> OPEN_MAKEUP_STATUSES =
            Set.of(MakeupRequestStatus.SENT, MakeupRequestStatus.OTHER_DATE_REQUESTED);

    private final TutoringRepository tutoringRepository;
    private final TutoringPolicyRepository tutoringPolicyRepository;
    private final CycleRepository cycleRepository;
    private final CycleSessionReader cycleSessionReader;
    private final SettlementReportCreator settlementReportCreator;
    private final InvoiceRepository invoiceRepository;
    private final ParticipantRepository participantRepository;
    private final MakeupRequestRepository makeupRequestRepository;
    private final SessionTimeChangeRepository timeChangeRepository;
    private final SessionRepository sessionRepository;
    private final Clock clock;

    /***
     * 함수 기능: 수업을 종료한다. 인정 회차가 있으면 이번 사이클을 닫고(다음 사이클은 열지 않음) 마지막 리포트 · 청구를 처리한다.
     * @param createFinalReport 마지막 리포트를 만들지. 인정 회차가 0이면 무시한다
     * @throws TutoringException 과외 없음(404_2) · 이미 종료(409_2)
     */
    @Transactional
    public TutoringEndResponse end(Long teacherId, Long tutoringId, boolean createFinalReport) {
        // 1. 잠금: 정산 실행 · 수업료 변경과 한 줄로 세운다.
        Tutoring tutoring = tutoringRepository.findByIdForUpdate(tutoringId)
                .filter(found -> !found.isDeleted() && found.getTeacher().getId().equals(teacherId))
                .orElseThrow(() -> new TutoringException(TutoringErrorCode.TUTORING_NOT_FOUND));
        if (tutoring.getStatus() == TutoringStatus.ENDED) {
            throw new TutoringException(TutoringErrorCode.TUTORING_ENDED);
        }
        LocalDateTime now = LocalDateTime.now(clock);

        // 2. 이번 사이클 · 정책 · 인정 회차.
        Cycle cycle = cycleRepository.findByTutoringIdAndStatus(tutoringId, CycleStatus.IN_PROGRESS)
                .orElseThrow(() -> new ProjectException(GeneralErrorCode.INTERNAL_SERVER_ERROR));
        TutoringPolicy policy = TutoringPolicies
                .applicableTo(tutoringPolicyRepository.findAllByTutoringId(tutoringId), cycle.getCycleNo())
                .orElseThrow(() -> new ProjectException(GeneralErrorCode.INTERNAL_SERVER_ERROR));
        int recognized = cycleSessionReader.countRecognized(tutoringId, cycle.getId());

        // 3. 정산 · 청구.
        TutoringEndResponse.Settlement settlement = policy.getPaymentTiming() == PaymentTiming.POSTPAID
                ? settlePostpaid(tutoringId, cycle, policy, recognized, createFinalReport, now)
                : settlePrepaid(tutoringId, cycle, policy, recognized, createFinalReport, now);

        // 4. 종료 + 링크 보기 전용 30일.
        tutoring.end(now);
        LocalDateTime linkExpiresAt = now.plusDays(LINK_VIEW_DAYS);
        participantRepository.findAllByTutoringIdAndRemovedAtIsNullOrderById(tutoringId)
                .forEach(participant -> participant.expireLinkAt(linkExpiresAt));

        // 5. 앞으로의 수업 정리: 날짜를 아직 안 정한 보강 요청을 지우고, 보내기 전 시간 바꾸기를 취소한 뒤
        //    저장된 예정 회차를 FK 순서(시간 바꾸기 이력 → 보강 요청 → 회차)로 지운다.
        makeupRequestRepository.deleteAll(makeupRequestRepository.findOpenByTutoringId(tutoringId, OPEN_MAKEUP_STATUSES));
        timeChangeRepository.findAllByTutoringIdAndStatus(tutoringId, TimeChangeStatus.REQUESTED)
                .forEach(SessionTimeChange::cancel);
        List<Long> scheduledIds = sessionRepository.findScheduledIds(tutoringId);
        if (!scheduledIds.isEmpty()) {
            timeChangeRepository.deleteAllBySessionIdIn(scheduledIds);
            makeupRequestRepository.deleteAllByMakeupSessionIdIn(scheduledIds);
            sessionRepository.deleteAllByIdIn(scheduledIds);
        }

        log.info("[과외 종료] tutoringId={}, finalReport={}", tutoringId, createFinalReport);
        return new TutoringEndResponse(tutoringId, tutoring.getStatus(), now, linkExpiresAt, settlement);
    }

    // 후불: 인정 회차가 있으면 사이클을 닫고 '마지막 정산'(FINAL)을 인정 n회 × 회당 단가로 청구한다.
    private TutoringEndResponse.Settlement settlePostpaid(Long tutoringId, Cycle cycle, TutoringPolicy policy,
                                                         int recognized, boolean createFinalReport,
                                                         LocalDateTime now) {
        if (recognized == 0) {
            return null;
        }
        Long reportId = closeCycle(tutoringId, cycle, createFinalReport, now);
        TutoringEndCalculator.Result result = TutoringEndCalculator.calculate(policy, recognized, null);
        InvoiceSnapshot snapshot = InvoiceSnapshot.of(policy, recognized,
                cycleSessionReader.period(tutoringId, cycle.getId()).start(),
                cycleSessionReader.canceledIn(tutoringId, cycle.getId()));
        Invoice invoice = invoiceRepository.save(Invoice.issue(policy, cycle.getId(), reportId, InvoiceKind.FINAL,
                result.finalAmount(), snapshot));
        return new TutoringEndResponse.Settlement(recognized, reportId, item(invoice), 0);
    }

    // 선불: 이번 사이클 청구(FIRST · NEXT)를 받은 돈에 맞춘다. 진행한 회차 값보다 덜 받았으면 청구액을 그 값으로 바꾸고,
    // 그 이상 받았으면 받은 돈으로 마감(일부 입금이면 청구액을 받은 돈으로 낮춤)하고 남는 돈을 돌려 드릴 금액으로 남긴다.
    private TutoringEndResponse.Settlement settlePrepaid(Long tutoringId, Cycle cycle, TutoringPolicy policy,
                                                        int recognized, boolean createFinalReport,
                                                        LocalDateTime now) {
        Optional<Invoice> current = invoiceRepository
                .findFirstByBilledCycleIdAndStatusNotOrderByIdDesc(cycle.getId(), InvoiceStatus.CANCELED)
                .flatMap(found -> invoiceRepository.findByIdForUpdate(found.getId()));
        TutoringEndCalculator.Result result = TutoringEndCalculator.calculate(policy, recognized,
                current.orElse(null));
        current.ifPresent(invoice -> {
            if (result.prepaidPaid()) {
                if (result.finalAmount() < invoice.getAmount()) {
                    invoice.adjustAmount(result.finalAmount(), PREPAID_END_REASON.formatted(recognized),
                            AdjustedBy.SYSTEM);
                }
                invoice.recordRefundable(result.refundableAmount());
            } else if (recognized == 0) {
                // 한 번도 수업하지 않고 끝내면 받을 교육비가 없다.
                invoice.cancel(now);
            } else {
                invoice.adjustAmount(result.finalAmount(), PREPAID_END_REASON.formatted(recognized), AdjustedBy.SYSTEM);
            }
        });

        if (recognized == 0) {
            return null;
        }
        Long reportId = closeCycle(tutoringId, cycle, createFinalReport, now);
        return new TutoringEndResponse.Settlement(recognized, reportId, current.map(this::item).orElse(null),
                result.refundableAmount());
    }

    // 사이클을 닫는다 (다음 사이클은 열지 않음). 마지막 리포트를 고르면 같은 트랜잭션에서 만든다.
    private Long closeCycle(Long tutoringId, Cycle cycle, boolean createFinalReport, LocalDateTime now) {
        cycle.settle(now);
        return createFinalReport ? settlementReportCreator.create(tutoringId, cycle.getId()) : null;
    }

    private TutoringEndResponse.InvoiceItem item(Invoice invoice) {
        return new TutoringEndResponse.InvoiceItem(invoice.getId(), invoice.displayName(), invoice.getAmount());
    }
}
