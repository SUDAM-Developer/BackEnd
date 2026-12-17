package com.sudam.global.seed;

import com.sudam.domain.cycle.entity.Cycle;
import com.sudam.domain.cycle.repository.CycleRepository;
import com.sudam.domain.invoice.repository.InvoiceRepository;
import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.ParticipantLabel;
import com.sudam.domain.participant.repository.ParticipantRepository;
import com.sudam.domain.participant.service.LinkTokenGenerator;
import com.sudam.domain.record.entity.SessionProgress;
import com.sudam.domain.record.entity.SessionRecord;
import com.sudam.domain.record.repository.SessionProgressRepository;
import com.sudam.domain.record.repository.SessionRecordRepository;
import com.sudam.domain.session.entity.Session;
import com.sudam.domain.session.repository.SessionRepository;
import com.sudam.domain.report.entity.SettlementReport;
import com.sudam.domain.report.repository.SettlementReportRepository;
import com.sudam.domain.report.repository.SettlementReportViewRepository;
import com.sudam.domain.settlement.port.SettlementReportCreator;
import com.sudam.domain.tutoring.entity.Textbook;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringPolicy;
import com.sudam.domain.tutoring.entity.TutoringSchedule;
import com.sudam.domain.tutoring.entity.TutoringSetting;
import com.sudam.domain.tutoring.enums.ParentUpdateFrequency;
import com.sudam.domain.tutoring.enums.PaymentTiming;
import com.sudam.domain.tutoring.enums.PresetType;
import com.sudam.domain.tutoring.enums.ProgressUnit;
import com.sudam.domain.tutoring.repository.TextbookRepository;
import com.sudam.domain.tutoring.repository.TutoringPolicyRepository;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import com.sudam.domain.tutoring.repository.TutoringScheduleRepository;
import com.sudam.domain.tutoring.repository.TutoringSettingRepository;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.entity.Terms;
import com.sudam.domain.user.entity.User;
import com.sudam.domain.user.entity.UserTermsAgreement;
import com.sudam.domain.user.enums.Provider;
import com.sudam.domain.user.enums.OnboardingStage;
import com.sudam.domain.user.enums.Subject;
import com.sudam.domain.user.enums.TermsCode;
import com.sudam.domain.user.repository.TeacherProfileRepository;
import com.sudam.domain.user.repository.TermsRepository;
import com.sudam.domain.user.repository.UserRepository;
import com.sudam.domain.user.repository.UserTermsAgreementRepository;
import com.sudam.global.util.SchoolYear;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BinaryOperator;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 시연용 가상 데이터를 만든다. 정산 서비스를 거치지 않고 엔티티를 직접 만들어 저장한다.
 * 정산 리포트만은 실제 리포트 생성기(SettlementReportCreator)로 만들어 통계 계산을 정산과 맞춘다.
 * sudam.seed.enabled = true일 때만 빈이 생긴다 (실행기와 같은 조건).
 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "sudam.seed", name = "enabled", havingValue = "true")
public class DemoSeedService {

    private static final String TEACHER_EMAIL = "seed-teacher@sudam.test";
    private static final String TEACHER_NAME = "한서윤";
    private static final String BANK_NAME = "국민은행";
    private static final String BANK_CODE = "004";
    private static final String FAKE_PHONE_PREFIX = "010000000"; // + 두 자리 = 010-0000-00xx
    private static final String FAKE_ACCOUNT_PREFIX = "000000-00-0000"; // + 두 자리
    private static final int LESSON_MINUTES = 90;
    // 수입 화면용 과외는 사이클 1을 5주 전에 열고 1주 전에 정산했다고 둔다 (화면에는 날짜가 드러나지 않음).
    private static final int INCOME_CYCLE_START_WEEKS_AGO = 5;
    private static final int INCOME_CYCLE_SETTLED_DAYS_AGO = 7;

    private final UserRepository userRepository;
    private final TeacherProfileRepository teacherProfileRepository;
    private final TermsRepository termsRepository;
    private final UserTermsAgreementRepository userTermsAgreementRepository;
    private final TutoringRepository tutoringRepository;
    private final TutoringScheduleRepository tutoringScheduleRepository;
    private final TextbookRepository textbookRepository;
    private final TutoringPolicyRepository tutoringPolicyRepository;
    private final TutoringSettingRepository tutoringSettingRepository;
    private final ParticipantRepository participantRepository;
    private final CycleRepository cycleRepository;
    private final InvoiceRepository invoiceRepository;
    private final SessionRepository sessionRepository;
    private final SessionRecordRepository sessionRecordRepository;
    private final SessionProgressRepository sessionProgressRepository;
    private final SettlementReportCreator settlementReportCreator;
    private final SettlementReportRepository settlementReportRepository;
    private final SettlementReportViewRepository settlementReportViewRepository;
    private final DemoSeedResetter demoSeedResetter;
    private final DemoTutoringBackdater demoTutoringBackdater;
    private final LinkTokenGenerator linkTokenGenerator;
    private final Clock clock;

    /***
     * 함수 기능: 시드 선생님 · 온보딩(프로필 · 약관) · 과외 5개를 한 트랜잭션에서 만든다. 중간에 실패하면 전부 롤백된다.
     *          시드 선생님에게 과외가 하나라도 있으면 아무것도 만들지 않는다 (반복 부팅해도 한 번만 생김).
     *          reset이면 그 확인 전에 시드 선생님의 과외를 먼저 지운다. 같은 트랜잭션이라 다시 만들다 실패하면 삭제도 롤백된다.
     * @param teacherKakaoId 시드 선생님의 카카오 회원번호 (같은 회원이 있으면 그 회원을 쓴다)
     * @param reset          true면 시드 선생님의 과외를 지우고 처음 상태로 다시 만든다 (sudam.seed.reset)
     * @return 만들었는지 여부와 시연에 필요한 ID
     */
    @Transactional
    public DemoSeedResult seed(String teacherKakaoId, boolean reset) {
        User teacherUser = userRepository.findByProviderAndProviderId(Provider.KAKAO, teacherKakaoId)
                .orElseGet(() -> userRepository.save(User.createTeacher(Provider.KAKAO, teacherKakaoId, TEACHER_EMAIL)));
        if (reset) {
            demoSeedResetter.deleteTutoringsOf(teacherUser.getId());
        }
        if (tutoringRepository.existsByTeacherId(teacherUser.getId())) {
            return DemoSeedResult.skipped(teacherUser.getId(), teacherUser.getRole());
        }

        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate today = now.toLocalDate();

        TeacherProfile teacher = teacherProfileRepository.findById(teacherUser.getId())
                .orElseGet(() -> teacherProfileRepository.save(
                        TeacherProfile.create(teacherUser, TEACHER_NAME, List.of(Subject.ENGLISH), null)));
        agreeCurrentRequiredTerms(teacherUser, now);

        int seq = 1;
        for (DemoIncomeCard card : DemoIncomeCard.ALL) {
            createIncomeTutoring(teacher, card, seq++, now);
        }
        DemoTutoring demo = createDemoTutoring(teacher, seq, now);
        // 과외가 있는 선생님은 첫 과외 생성 시각 · 가입 단계도 있어야 도달 가능한 상태다.
        teacher.markFirstTutoringCreated(now);
        if (teacher.getOnboardingStage() == null) {
            teacher.chooseStage(OnboardingStage.TEACHING);
        }

        return DemoSeedResult.created(teacherUser.getId(), teacherUser.getRole(), demo.tutoring().getId(),
                demo.schedules().get(today.getDayOfWeek()).getId(), today);
    }

    // 현재 시행 중인(code별 최신 version) 필수 약관 중 아직 동의하지 않은 것만 동의를 추가한다.
    private void agreeCurrentRequiredTerms(User user, LocalDateTime now) {
        List<Terms> required = termsRepository.findByEffectiveAtLessThanEqual(now).stream()
                .collect(Collectors.toMap(Terms::getCode, Function.identity(),
                        BinaryOperator.maxBy(Comparator.comparingInt(Terms::getVersion))))
                .values().stream()
                .filter(Terms::isRequired)
                .toList();
        if (required.isEmpty()) {
            return;
        }
        Set<Long> agreed = userTermsAgreementRepository.findByUserIdAndTermsIn(user.getId(), required).stream()
                .map(agreement -> agreement.getTerms().getId())
                .collect(Collectors.toSet());
        userTermsAgreementRepository.saveAll(required.stream()
                .filter(terms -> !agreed.contains(terms.getId()))
                .map(terms -> UserTermsAgreement.agree(user, terms))
                .toList());
    }

    /***
     * 함수 기능: 수입 화면 카드 1장을 만든다. 사이클 1 SETTLED · 사이클 2 IN_PROGRESS, 사이클 2를 청구하는 선불 청구.
     *          사이클 1에 회차 · 기록 · 진도를 깔고, 실제 정산과 같은 순서
     *          (사이클 1 정산 → 사이클 2 열기 → 리포트 생성 → 청구 발행)로 리포트를 만들어 청구에 연결한다.
     *          리포트를 직접 만들지 않고 생성기를 쓰는 이유는 통계 · 진도 표가 실제 정산과 같은 계산으로 나오게 하기 위해서다.
     *          UT에서는 AI 생성을 빼므로 리포트에 카드의 AI 초안 코멘트를 확인 전 상태로 넣는다 (같은 트랜잭션이라 변경 감지로 저장).
     */
    private void createIncomeTutoring(TeacherProfile teacher, DemoIncomeCard card, int seq, LocalDateTime now) {
        LocalDate cycleStartDate = now.toLocalDate().minusWeeks(INCOME_CYCLE_START_WEEKS_AGO);
        DemoTutoring base = createBase(teacher, card.studentName(), card.gradeLevel(), card.lessonDays(),
                card.lessonStart(), cycleStartDate, card.textbookName(), card.settlementSessionCount(),
                card.tuitionFee(), card.unpaidReminderEnabled(), seq, now);

        Cycle first = cycleRepository.save(Cycle.open(base.tutoring(), 1, cycleStartDate.atStartOfDay()));
        createRecordedSessions(base, first, card.firstCycleLessonDates(cycleStartDate), card.notes());

        LocalDateTime settledAt = now.minusDays(INCOME_CYCLE_SETTLED_DAYS_AGO);
        first.settle(settledAt);
        Cycle second = cycleRepository.save(Cycle.open(base.tutoring(), 2, settledAt));

        Long reportId = settlementReportCreator.create(base.tutoring().getId(), first.getId());
        SettlementReport report = settlementReportRepository.findById(reportId)
                .orElseThrow(() -> new IllegalStateException("방금 만든 리포트가 없습니다. reportId=" + reportId));
        // 생성 시각은 null: 시드 기록의 수정 시각이 시드 실행 시각이라, 시각을 넣으면 '기록이 바뀌었어요'가 잘못 켜진다
        report.applyAiDraft(card.aiDraftComment(), List.of(), null);
        card.deliverReport(report, base.parent(), settledAt).ifPresent(settlementReportViewRepository::save);
        invoiceRepository.save(card.issueInvoice(base.policy(), second.getId(), reportId, cycleStartDate,
                base.parent(), now));
    }

    // 김서아: 사이클 1 IN_PROGRESS에 오늘 전 7회 기록. 오늘 회차 · 청구는 만들지 않는다 (오늘 기록하면 8/8로 정산).
    private DemoTutoring createDemoTutoring(TeacherProfile teacher, int seq, LocalDateTime now) {
        LocalDate today = now.toLocalDate();
        List<DayOfWeek> days = DemoLessonPlan.lessonDays(today);
        List<LocalDate> dates = DemoLessonPlan.pastLessonDates(today, days, DemoLessonPlan.RECORDED_SESSION_COUNT);
        LocalDate firstDate = dates.getFirst();

        DemoTutoring demo = createBase(teacher, DemoLessonPlan.STUDENT_NAME, DemoLessonPlan.GRADE_LEVEL, days,
                DemoLessonPlan.LESSON_START, firstDate, DemoLessonPlan.TEXTBOOK_NAME,
                DemoLessonPlan.SETTLEMENT_SESSION_COUNT, DemoLessonPlan.TUITION_FEE, false, seq, now);
        Cycle cycle = cycleRepository.save(Cycle.open(demo.tutoring(), 1, firstDate.atStartOfDay()));
        createRecordedSessions(demo, cycle, dates, DemoLessonPlan.NOTES);
        return demo;
    }

    // 날짜마다 완료한 정규 회차 + 기록 + 진도(회차마다 2단원씩)를 만든다. dates와 notes는 같은 길이 · 같은 순서다.
    private void createRecordedSessions(DemoTutoring tutoring, Cycle cycle, List<LocalDate> dates,
                                        List<DemoLessonPlan.LessonNote> notes) {
        for (int i = 0; i < dates.size(); i++) {
            LocalDate date = dates.get(i);
            DemoLessonPlan.LessonNote note = notes.get(i);
            Session session = sessionRepository.save(Session.completeRegular(tutoring.tutoring(), cycle,
                    tutoring.schedules().get(date.getDayOfWeek()), date));
            sessionRecordRepository.save(SessionRecord.create(session, note.understanding(),
                    note.previousHomeworkResult(), note.nextHomework(), note.observationMemo()));
            sessionProgressRepository.save(SessionProgress.create(session, tutoring.textbook(),
                    DemoLessonPlan.progressStart(i), DemoLessonPlan.progressEnd(i)));
        }
    }

    // 과외마다 공통: 과외 · 수업 일정 · 교재 1권 · 정책 · 공유 설정 · 학부모(링크 토큰 발급).
    private DemoTutoring createBase(TeacherProfile teacher, String studentName, int gradeLevel,
                                    List<DayOfWeek> lessonDays, LocalTime lessonStart, LocalDate effectiveFrom,
                                    String textbookName, int settlementSessionCount, int tuitionFee,
                                    boolean unpaidReminderEnabled, int seq, LocalDateTime now) {
        Tutoring tutoring = tutoringRepository.save(Tutoring.builder()
                .teacher(teacher)
                .subjects(List.of(Subject.ENGLISH))
                .studentName(studentName)
                .gradeLevel(gradeLevel)
                .gradeSchoolYear(SchoolYear.of(now.toLocalDate()))
                .build());
        // 일정 시작일보다 늦게 만든 과외는 실제로 생길 수 없어서 생성 시각을 일정 시작일로 당긴다.
        demoTutoringBackdater.backdate(tutoring, effectiveFrom.atStartOfDay());

        Map<DayOfWeek, TutoringSchedule> schedules = new EnumMap<>(DayOfWeek.class);
        for (DayOfWeek day : lessonDays) {
            schedules.put(day, tutoringScheduleRepository.save(TutoringSchedule.builder()
                    .tutoring(tutoring)
                    .dayOfWeek(day.getValue())
                    .startTime(lessonStart)
                    .endTime(lessonStart.plusMinutes(LESSON_MINUTES))
                    .effectiveFrom(effectiveFrom)
                    .build()));
        }

        Textbook textbook = textbookRepository.save(Textbook.builder()
                .tutoring(tutoring)
                .name(textbookName)
                .progressUnit(ProgressUnit.UNIT)
                .startPosition(0)
                .build());

        TutoringPolicy policy = tutoringPolicyRepository.save(TutoringPolicy.builder()
                .tutoring(tutoring)
                .effectiveCycleNo(1)
                .settlementSessionCnt(settlementSessionCount)
                .paymentTiming(PaymentTiming.PREPAID)
                .tuitionFee(tuitionFee)
                .bankCode(BANK_CODE)
                .bankName(BANK_NAME)
                .accountNumber(FAKE_ACCOUNT_PREFIX + twoDigits(seq))
                .accountHolder(TEACHER_NAME)
                .build());

        tutoringSettingRepository.save(TutoringSetting.builder()
                .tutoring(tutoring)
                .presetType(PresetType.SIMPLE)
                .parentUpdateFrequency(ParentUpdateFrequency.AT_SETTLEMENT)
                .homeworkNotifyEnabled(false)
                .unpaidReminderEnabled(unpaidReminderEnabled)
                .build());

        Participant parent = Participant.createParent(tutoring, ParticipantLabel.MOTHER,
                FAKE_PHONE_PREFIX + twoDigits(seq));
        parent.issueLinkToken(linkTokenGenerator.generate(), now);
        participantRepository.save(parent);

        return new DemoTutoring(tutoring, Map.copyOf(schedules), textbook, policy, parent);
    }

    private static String twoDigits(int seq) {
        return String.format("%02d", seq);
    }

    private record DemoTutoring(Tutoring tutoring, Map<DayOfWeek, TutoringSchedule> schedules, Textbook textbook,
                                TutoringPolicy policy, Participant parent) {
    }
}
