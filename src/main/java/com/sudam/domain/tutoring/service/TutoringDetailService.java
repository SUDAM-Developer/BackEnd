package com.sudam.domain.tutoring.service;

import com.sudam.domain.consult.repository.ConsultStudentRepository;
import com.sudam.domain.curriculum.entity.Curriculum;
import com.sudam.domain.tutoring.enums.PaymentTiming;
import com.sudam.domain.invoice.repository.InvoiceRepository;
import com.sudam.domain.invoice.enums.InvoiceStatus;
import com.sudam.domain.curriculum.repository.CurriculumRepository;
import com.sudam.domain.cycle.enums.CycleStatus;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.function.Function;
import com.sudam.domain.cycle.repository.CycleRepository;
import com.sudam.domain.cycle.entity.Cycle;
import com.sudam.domain.invoice.entity.Invoice;
import com.sudam.domain.makeup.entity.MakeupRequest;
import com.sudam.domain.makeup.enums.MakeupRequestStatus;
import com.sudam.domain.makeup.repository.MakeupRequestRepository;
import com.sudam.domain.share.repository.LinkShareRepository;
import com.sudam.domain.share.repository.MakeupShareSentAt;
import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.NotificationConsent;
import com.sudam.domain.participant.enums.ParticipantRole;
import com.sudam.domain.participant.enums.ReceiveMethod;
import com.sudam.domain.participant.repository.ParticipantRepository;
import com.sudam.domain.record.repository.SessionProgressRepository;
import com.sudam.domain.record.repository.TextbookLastPosition;
import com.sudam.domain.session.entity.Session;
import com.sudam.domain.session.enums.SessionStatus;
import com.sudam.domain.session.service.CycleTimeline;
import com.sudam.domain.session.service.LessonCalendar;
import com.sudam.domain.session.service.LessonSlot;
import com.sudam.domain.tutoring.dto.response.TutoringDetailResponse;
import com.sudam.domain.tutoring.entity.Textbook;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringPolicies;
import com.sudam.domain.tutoring.entity.TutoringPolicy;
import com.sudam.domain.tutoring.entity.TutoringSchedule;
import com.sudam.domain.tutoring.entity.TutoringSetting;
import com.sudam.domain.tutoring.enums.Bank;
import com.sudam.domain.tutoring.enums.ReceiveStatus;
import com.sudam.domain.tutoring.enums.TutoringStatus;
import com.sudam.domain.tutoring.exception.TutoringException;
import com.sudam.domain.tutoring.exception.code.TutoringErrorCode;
import com.sudam.domain.tutoring.repository.TextbookRepository;
import com.sudam.domain.tutoring.repository.TutoringPolicyRepository;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import com.sudam.domain.tutoring.repository.TutoringScheduleRepository;
import com.sudam.domain.tutoring.repository.TutoringSettingRepository;
import com.sudam.global.exception.ProjectException;
import com.sudam.global.exception.code.GeneralErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 선생님 학생 상세 (T-17). 과외 하나의 정산 조건 · 교재 · 공유 설정 · 받는 사람 · 일정을 카드 순서대로 모은다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TutoringDetailService {

    // 다가오는 수업을 찾는 범위. 일정 탭 daily '다가오는 수업'과 같은 8주
    private static final int UPCOMING_WEEKS = 8;
    // 일정 카드에 보여 줄 보강 요청: 학부모가 고르는 중 · 다른 날짜 요청 · 날짜 확정
    private static final Set<MakeupRequestStatus> OPEN_MAKEUP_STATUSES = Set.of(
            MakeupRequestStatus.SENT, MakeupRequestStatus.OTHER_DATE_REQUESTED, MakeupRequestStatus.SELECTED);

    private final TutoringRepository tutoringRepository;
    private final TutoringPolicyRepository tutoringPolicyRepository;
    private final TutoringScheduleRepository tutoringScheduleRepository;
    private final TutoringSettingRepository tutoringSettingRepository;
    private final TextbookRepository textbookRepository;
    private final SessionProgressRepository sessionProgressRepository;
    private final ParticipantRepository participantRepository;
    private final MakeupRequestRepository makeupRequestRepository;
    private final LinkShareRepository linkShareRepository;
    private final LessonCalendar lessonCalendar;
    private final CycleRepository cycleRepository;
    private final NextCycleStartFinder nextCycleStartFinder;
    private final InvoiceRepository invoiceRepository;
    private final Clock clock;
    private final CurriculumRepository curriculumRepository;
    private final ConsultStudentRepository consultStudentRepository;

    /***
     * 함수 기능: 선생님 본인 과외의 학생 상세를 돌려준다.
     * @param teacherId  로그인한 선생님 ID
     * @param tutoringId 과외 ID
     * @return 학생 · 사이클 · 정산 조건 · 교재 · 공유 설정 · 받는 사람 · 일정 · 다음 수업과 진행 중 보강
     * @throws TutoringException 과외가 없거나, 삭제됐거나, 다른 선생님 과외면 TUTORING404_2
     */
    public TutoringDetailResponse get(Long teacherId, Long tutoringId) {
        Tutoring tutoring = tutoringRepository.findById(tutoringId)
                .filter(found -> !found.isDeleted() && found.getTeacher().getId().equals(teacherId))
                .orElseThrow(() -> new TutoringException(TutoringErrorCode.TUTORING_NOT_FOUND));
        LocalDate today = LocalDate.now(clock);
        int grade = GradeLabel.currentLevel(tutoring.getGradeLevel(), tutoring.getGradeSchoolYear(), today);
        boolean needsGuardianConsent = tutoring.needsGuardianConsent(today);

        CycleTimeline timeline = lessonCalendar.timelines(List.of(tutoring)).get(tutoring.getId());
        List<TutoringPolicy> policies = tutoringPolicyRepository.findAllByTutoringId(tutoring.getId());
        // 예정 수업료가 있을 때만 다음 사이클 시작일을 예측한다 (일정을 반년 치 펼치는 계산이라).
        boolean hasScheduled = tutoring.getStatus() == TutoringStatus.ACTIVE && policies.stream()
                .anyMatch(policy -> policy.getEffectiveCycleNo() > timeline.currentCycleNo());
        LocalDate nextCycleStart = hasScheduled ? nextCycleStartFinder.find(tutoring).orElse(null) : null;
        List<Participant> participants = participantRepository.findAllByTutoringIdAndRemovedAtIsNullOrderById(
                tutoring.getId());

        TutoringDetailResponse.CurriculumCard curriculumCard = curriculumCard(tutoring);

        return new TutoringDetailResponse(
                tutoring.getId(),
                tutoring.getStatus(),
                tutoring.getEndedAt(),
                new TutoringDetailResponse.Student(tutoring.getStudentName(), grade,
                        GradeLabel.label(grade, tutoring.getGradeOther()), tutoring.getGradeOther(),
                        tutoring.subjectNames(), needsGuardianConsent),
                new TutoringDetailResponse.CycleItem(timeline.currentCycleNo(), timeline.recognizedCount(),
                        timeline.settlementSessionCount()),
                currentPolicy(tutoring, policies, timeline.currentCycleNo()),
                scheduledPolicy(tutoring, policies, timeline.currentCycleNo(), nextCycleStart),
                policyHistory(tutoring, policies, timeline.currentCycleNo(), nextCycleStart),
                textbooks(tutoring, today),
                curriculumCard,
                curriculumDraft(tutoring, curriculumCard),
                settings(tutoring),
                receivers(participants, needsGuardianConsent),
                schedules(tutoring, today),
                upcoming(tutoring, participants, today),
                endPreview(tutoring, policies, timeline));
    }

    // 진행 중 사이클에 적용되는 정책. 과외 만들기가 1사이클 정책을 항상 만들므로 없으면 데이터 오류다.
    private TutoringDetailResponse.Policy currentPolicy(Tutoring tutoring, List<TutoringPolicy> policies,
                                                        int currentCycleNo) {
        TutoringPolicy policy = TutoringPolicies
                .applicableTo(policies, currentCycleNo)
                .orElseThrow(() -> new ProjectException(GeneralErrorCode.INTERNAL_SERVER_ERROR));
        // 은행 목록에 있는 은행이면 목록 표시 이름으로 맞춘다 (지난 과외 계좌와 같은 규칙).
        String bankName = BankCatalog.findByCode(policy.getBankCode())
                .map(Bank::getDisplayName)
                .orElse(policy.getBankName());
        return new TutoringDetailResponse.Policy(policy.getId(), policy.getSettlementSessionCnt(),
                policy.getPaymentTiming(), policy.getTuitionFee(), Invoice.unitPriceOf(policy),
                policy.isSameDayCancelRecognized(),
                new TutoringDetailResponse.Account(policy.getBankCode(), bankName, policy.getAccountNumber(),
                        policy.getAccountHolder()));
    }

    // 다음 사이클 이후에 적용될 예정 수업료 (수업료 바꾸기는 진행 중 + 1에만 만든다). 종료한 과외는 없음.
    private TutoringDetailResponse.ScheduledPolicy scheduledPolicy(Tutoring tutoring, List<TutoringPolicy> policies,
                                                                   int currentCycleNo, LocalDate nextCycleStart) {
        if (tutoring.getStatus() != TutoringStatus.ACTIVE) {
            return null;
        }
        return TutoringPolicies.applicableTo(policies, currentCycleNo + 1)
                .filter(policy -> policy.getEffectiveCycleNo() > currentCycleNo)
                .map(policy -> new TutoringDetailResponse.ScheduledPolicy(policy.getId(), policy.getEffectiveCycleNo(),
                        nextCycleStart, policy.getTuitionFee(), Invoice.unitPriceOf(policy)))
                .orElse(null);
    }

    // 변경 이력: 사이클마다 실제로 적용되는 줄만(같은 사이클에 여러 줄이면 나중 것), 최신순.
    private List<TutoringDetailResponse.PolicyHistoryItem> policyHistory(Tutoring tutoring,
                                                                         List<TutoringPolicy> policies,
                                                                         int currentCycleNo,
                                                                         LocalDate nextCycleStart) {
        Map<Integer, LocalDate> cycleStarts = cycleRepository.findAllByTutoringIdOrderByCycleNo(tutoring.getId())
                .stream()
                .collect(Collectors.toMap(Cycle::getCycleNo, cycle -> cycle.getStartedAt().toLocalDate()));
        Map<Integer, TutoringPolicy> effective = policies.stream()
                .collect(Collectors.toMap(TutoringPolicy::getEffectiveCycleNo, Function.identity(),
                        (earlier, later) -> later.getId() > earlier.getId() ? later : earlier));
        boolean active = tutoring.getStatus() == TutoringStatus.ACTIVE;
        return effective.values().stream()
                .sorted(Comparator.comparing(TutoringPolicy::getEffectiveCycleNo).reversed())
                .map(policy -> {
                    boolean scheduled = active && policy.getEffectiveCycleNo() > currentCycleNo;
                    return new TutoringDetailResponse.PolicyHistoryItem(policy.getId(), policy.getEffectiveCycleNo(),
                            scheduled ? nextCycleStart : cycleStarts.get(policy.getEffectiveCycleNo()),
                            policy.getSettlementSessionCnt(), policy.getPaymentTiming(), policy.getTuitionFee(),
                            scheduled);
                })
                .toList();
    }

    // [수업 종료] 시트 금액. 종료 API와 같은 계산이고, 선불이면 이번 사이클 청구의 입금 여부를 본다.
    private TutoringDetailResponse.EndPreview endPreview(Tutoring tutoring, List<TutoringPolicy> policies,
                                                         CycleTimeline timeline) {
        if (tutoring.getStatus() != TutoringStatus.ACTIVE) {
            return null;
        }
        TutoringPolicy policy = TutoringPolicies.applicableTo(policies, timeline.currentCycleNo())
                .orElseThrow(() -> new ProjectException(GeneralErrorCode.INTERNAL_SERVER_ERROR));
        Invoice prepaidInvoice = policy.getPaymentTiming() == PaymentTiming.PREPAID
                ? cycleRepository.findByTutoringIdAndStatus(tutoring.getId(), CycleStatus.IN_PROGRESS)
                        .flatMap(cycle -> invoiceRepository.findFirstByBilledCycleIdAndStatusNotOrderByIdDesc(
                                cycle.getId(), InvoiceStatus.CANCELED))
                        .orElse(null)
                : null;
        TutoringEndCalculator.Result result = TutoringEndCalculator.calculate(policy, timeline.recognizedCount(),
                prepaidInvoice);
        return new TutoringDetailResponse.EndPreview(result.recognizedCount(), result.settlementSessionCount(),
                result.unitPrice(), result.paymentTiming(), result.finalAmount(), result.refundableAmount(),
                result.prepaidPaid());
    }

    // 교재별 마지막 진도: 오늘까지의 회차 진도 중 최신 행. 기록이 없으면 시작 진도 (기록 화면과 같은 규칙).
    private List<TutoringDetailResponse.TextbookItem> textbooks(Tutoring tutoring, LocalDate today) {
        Map<Long, Integer> lastPositions = new HashMap<>();
        for (TextbookLastPosition position : sessionProgressRepository.findPositionsBefore(tutoring.getId(),
                today.plusDays(1))) {
            lastPositions.putIfAbsent(position.textbookId(), position.endPosition());
        }
        return textbookRepository.findAllByTutoringIdOrderById(tutoring.getId()).stream()
                .map(textbook -> new TutoringDetailResponse.TextbookItem(textbook.getId(), textbook.getName(),
                        textbook.getProgressUnit(), textbook.getCustomUnitLabel(),
                        lastPositions.getOrDefault(textbook.getId(), textbook.getStartPosition()),
                        textbook.getEndedAt() != null))
                .toList();
    }

    // 과외 만들기가 설정 행을 항상 만들므로 없으면 데이터 오류다.
    private TutoringDetailResponse.Settings settings(Tutoring tutoring) {
        TutoringSetting setting = tutoringSettingRepository.findById(tutoring.getId())
                .orElseThrow(() -> new ProjectException(GeneralErrorCode.INTERNAL_SERVER_ERROR));
        return new TutoringDetailResponse.Settings(setting.getParentUpdateFrequency(),
                setting.isHomeworkNotifyEnabled(), setting.isUnpaidReminderEnabled(), setting.getPresetType());
    }

    // 학부모 먼저, 같은 역할은 등록 순 (조회가 id 순이고 정렬은 안정적이다).
    private List<TutoringDetailResponse.Receiver> receivers(List<Participant> participants,
                                                           boolean needsGuardianConsent) {
        return participants.stream()
                .sorted(Comparator.comparing(participant -> participant.getRole() != ParticipantRole.PARENT))
                .map(participant -> new TutoringDetailResponse.Receiver(participant.getId(), participant.getRole(),
                        participant.getLabel(), receiveStatus(participant, needsGuardianConsent)))
                .toList();
    }

    // 위에서부터 먼저 맞는 상태. 학생 행은 번호가 있을 때만 생기므로 '초대 안 함'은 여기서 나오지 않는다.
    private static ReceiveStatus receiveStatus(Participant participant, boolean needsGuardianConsent) {
        if (participant.getLinkToken() == null) {
            return ReceiveStatus.LINK_REVOKED;
        }
        if (participant.getReceiveMethod() == ReceiveMethod.NONE) {
            return ReceiveStatus.NOT_RECEIVING;
        }
        if (participant.getReceiveMethod() == ReceiveMethod.APP) {
            return ReceiveStatus.APP;
        }
        if (participant.getRole() == ParticipantRole.STUDENT
                && needsGuardianConsent && participant.getGuardianConsentAt() == null) {
            return ReceiveStatus.GUARDIAN_CONSENT_PENDING;
        }
        return switch (participant.getNotificationConsent()) {
            case REJECTED -> ReceiveStatus.CONSENT_REJECTED;
            case PENDING -> ReceiveStatus.INVITE_PENDING;
            case AGREED -> ReceiveStatus.LINK;
        };
    }

    private List<TutoringDetailResponse.Schedule> schedules(Tutoring tutoring, LocalDate today) {
        return tutoringScheduleRepository.findEffectiveIn(List.of(tutoring.getId()), today, today).stream()
                .sorted(Comparator.comparing(TutoringSchedule::getDayOfWeek)
                        .thenComparing(TutoringSchedule::getStartTime))
                .map(schedule -> new TutoringDetailResponse.Schedule(schedule.getId(), schedule.getDayOfWeek(),
                        schedule.getStartTime(), schedule.getEndTime()))
                .toList();
    }

    // 일정 카드는 수업 중이고 초대를 수락한 학부모가 있을 때만 보인다 (T-17 ⑥).
    private TutoringDetailResponse.Upcoming upcoming(Tutoring tutoring, List<Participant> participants,
                                                     LocalDate today) {
        boolean hasAgreedParent = participants.stream()
                .anyMatch(participant -> participant.getRole() == ParticipantRole.PARENT
                        && participant.getNotificationConsent() == NotificationConsent.AGREED);
        if (tutoring.getStatus() != TutoringStatus.ACTIVE || !hasAgreedParent) {
            return null;
        }
        return new TutoringDetailResponse.Upcoming(nextLesson(tutoring, today), makeup(tutoring, today));
    }

    // 지금 이후 첫 예정 회차 (휴강 · 오늘 이미 시작한 수업 제외). 8주 안에 없으면 null.
    private TutoringDetailResponse.NextLesson nextLesson(Tutoring tutoring, LocalDate today) {
        LocalDateTime now = LocalDateTime.now(clock);
        return lessonCalendar.lessonsOf(List.of(tutoring), today, today.plusWeeks(UPCOMING_WEEKS)).stream()
                .filter(slot -> slot.status() != SessionStatus.CANCELED)
                .filter(slot -> isAfter(slot, now))
                .findFirst()
                .map(slot -> new TutoringDetailResponse.NextLesson(slot.date(), slot.startTime(), slot.endTime(),
                        slot.sessionType(), slot.timeChanged()))
                .orElse(null);
    }

    private static boolean isAfter(LessonSlot slot, LocalDateTime now) {
        if (slot.date().isAfter(now.toLocalDate())) {
            return true;
        }
        return slot.date().equals(now.toLocalDate())
                && slot.startTime() != null && slot.startTime().isAfter(now.toLocalTime());
    }

    // 가장 최근의 진행 중 보강 요청.
    // - 선택 대기(SENT): 고를 수 있는 후보가 하나라도 남았을 때만. 모두 지나면 학부모 화면도 '후보날짜 만료'다.
    // - 날짜 확정(SELECTED): 그 보강이 아직 예정이고 날짜가 오늘 이후일 때만.
    // - 다른 날짜 요청(OTHER_DATE_REQUESTED): 선생님이 다시 조율할 때까지 진행 중.
    private TutoringDetailResponse.Makeup makeup(Tutoring tutoring, LocalDate today) {
        LocalDateTime now = LocalDateTime.now(clock);
        return makeupRequestRepository.findOpenByTutoringId(tutoring.getId(), OPEN_MAKEUP_STATUSES).stream()
                .filter(request -> switch (request.getStatus()) {
                    case SENT -> request.hasSelectableCandidateAt(now);
                    case SELECTED -> isUpcomingMakeup(request.getMakeupSession(), today);
                    case OTHER_DATE_REQUESTED -> true;
                })
                .findFirst()
                .map(this::toMakeup)
                .orElse(null);
    }

    private static boolean isUpcomingMakeup(Session makeupSession, LocalDate today) {
        return makeupSession != null && makeupSession.getStatus() == SessionStatus.SCHEDULED
                && !makeupSession.getSessionDate().isBefore(today);
    }

    private TutoringDetailResponse.Makeup toMakeup(MakeupRequest request) {
        Session makeupSession = request.selectedMakeupSession().orElse(null);
        LocalDateTime lastSharedAt = linkShareRepository.findLastMakeupSentAt(List.of(request.getId())).stream()
                .findFirst().map(MakeupShareSentAt::sentAt).orElse(null);
        return new TutoringDetailResponse.Makeup(request.getId(), request.getStatus(),
                makeupSession == null ? null : makeupSession.getSessionDate(),
                makeupSession == null ? null : makeupSession.getStartTime(),
                request.isCandidatesShared(lastSharedAt));
    }

    // 연결된 커리큘럼이 있으면 그것을, 없으면 이 과외용으로 받아 확인을 기다리는 커리큘럼을 준다 (7.2.3).
    // 끝난 과외에는 새로 연결할 수 없으므로 연결된 것만 본다.
    private TutoringDetailResponse.CurriculumCard curriculumCard(Tutoring tutoring) {
        Optional<Curriculum> linked = curriculumRepository.findByTutoringId(tutoring.getId())
                .filter(curriculum -> curriculum.getDeletedAt() == null);
        if (linked.isPresent()) {
            return toCurriculumCard(linked.get(), true);
        }
        if (tutoring.getStatus() != TutoringStatus.ACTIVE) {
            return null;
        }
        return curriculumRepository
                .findTopByConsultStudentTargetTutoringIdAndTutoringIsNullAndGeneratedAtIsNotNullAndDeletedAtIsNullOrderByIdDesc(
                        tutoring.getId())
                .map(curriculum -> toCurriculumCard(curriculum, false))
                .orElse(null);
    }

    private static TutoringDetailResponse.CurriculumCard toCurriculumCard(Curriculum curriculum, boolean linked) {
        return new TutoringDetailResponse.CurriculumCard(curriculum.getId(), curriculum.getGoal(),
                curriculum.getConsultStudent().getPeriodLabel(), curriculum.getConsultStudent().getFrequencyLabel(),
                linked);
    }

    // 입금 확인을 기다리는 동안에는 커리큘럼 행이 없다. 다시 들어왔을 때 빈 입력 화면이 열리지 않게 상담 학생을 준다.
    private TutoringDetailResponse.CurriculumDraft curriculumDraft(Tutoring tutoring,
                                                                  TutoringDetailResponse.CurriculumCard card) {
        if (card != null || tutoring.getStatus() != TutoringStatus.ACTIVE) {
            return null;
        }
        return consultStudentRepository
                .findTopByTargetTutoringIdAndTutoringIsNullAndDeletedAtIsNullOrderByIdDesc(tutoring.getId())
                .map(student -> new TutoringDetailResponse.CurriculumDraft(student.getId()))
                .orElse(null);
    }
}
