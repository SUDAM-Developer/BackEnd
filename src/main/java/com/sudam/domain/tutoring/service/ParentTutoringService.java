package com.sudam.domain.tutoring.service;

import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.intro.repository.TeacherIntroRepository;
import com.sudam.domain.intro.enums.IntroSectionKey;
import com.sudam.domain.intro.entity.TeacherIntroSection;
import com.sudam.domain.curriculum.repository.CurriculumRepository;
import com.sudam.domain.curriculum.enums.CurriculumTextbookRole;
import com.sudam.domain.curriculum.entity.CurriculumTextbook;
import com.sudam.domain.curriculum.entity.Curriculum;
import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.ParticipantRole;
import com.sudam.domain.participant.exception.ParticipantException;
import com.sudam.domain.participant.repository.ParticipantRepository;
import com.sudam.domain.participant.service.ParticipantLinkService;
import com.sudam.domain.schedule.repository.TeacherEventRepository;
import com.sudam.domain.session.enums.SessionStatus;
import com.sudam.domain.session.service.LessonCalendar;
import com.sudam.domain.session.service.LessonSlot;
import com.sudam.domain.tutoring.dto.response.GuardianConsentResponse;
import com.sudam.domain.tutoring.dto.response.ParentTutoringResponse;
import com.sudam.domain.tutoring.dto.response.StudentTutoringResponse;
import com.sudam.domain.tutoring.entity.Textbook;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringPolicies;
import com.sudam.domain.tutoring.entity.TutoringPolicy;
import com.sudam.domain.tutoring.entity.TutoringSchedule;
import com.sudam.domain.tutoring.enums.TutoringStatus;
import com.sudam.domain.tutoring.enums.UpcomingType;
import com.sudam.domain.tutoring.exception.TutoringException;
import com.sudam.domain.tutoring.exception.code.TutoringErrorCode;
import com.sudam.domain.tutoring.repository.TextbookRepository;
import com.sudam.domain.tutoring.repository.TutoringPolicyRepository;
import com.sudam.domain.tutoring.repository.TutoringScheduleRepository;
import com.sudam.global.exception.ProjectException;
import com.sudam.global.exception.code.GeneralErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * 학부모가 초대 카카오톡 링크(/l/{token})로 수업 계획서 · 과외 안내(L-07)를 연다.
 * 학부모가 처음 여는 링크라 여기서 초대 수락도 처리한다. 커리큘럼으로 만든 과외면 수업 계획서(plan)도 채운다 (#153).
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ParentTutoringService {

    // 다가오는 수업 · 첫 회차를 찾는 범위. 휴강이 이어져도 찾도록 daily '다가오는 수업'과 같은 8주로 둔다.
    private static final int LESSON_SEARCH_DAYS = 56;
    // 숙제 알림 동의 칸은 중2(만 14세 미만)까지만 보인다. 그 위는 학생 본인 동의로 받는다.
    private static final int HOMEWORK_CONSENT_MAX_GRADE = 8;

    private final ParticipantLinkService participantLinkService;
    private final ParticipantRepository participantRepository;
    private final TutoringScheduleRepository tutoringScheduleRepository;
    private final TextbookRepository textbookRepository;
    private final TutoringPolicyRepository tutoringPolicyRepository;
    private final LessonCalendar lessonCalendar;
    private final TeacherEventRepository teacherEventRepository;
    private final Clock clock;
    private final CurriculumRepository curriculumRepository;
    private final TeacherIntroRepository teacherIntroRepository;

    /***
     * 함수 기능: 링크 토큰의 학부모에게 과외 안내를 돌려준다. 링크를 처음 연 것이면 초대 수락으로 처리한다.
     *          조회가 실패하면 수락도 함께 롤백된다.
     * @param linkToken 학부모 링크 토큰
     * @return 선생님 · 과목 · 학생, 일정 · 교재 · 정산 방식, 다가오는 수업 · 공유 일정, 숙제 알림 동의 칸 (금액 · 계좌 없음)
     * @throws ParticipantException 링크가 없거나 만료 · 폐기됐거나 학부모가 아니면 PARTICIPANT404_1
     */
    @Transactional
    public ParentTutoringResponse get(String linkToken) {
        Participant parent = participantLinkService.resolveParent(linkToken);
        participantLinkService.acceptInvite(parent);

        Tutoring tutoring = parent.getTutoring();
        LocalDate today = LocalDate.now(clock);

        ParentTutoringResponse.Header header = new ParentTutoringResponse.Header(
                tutoring.getTeacher().getName(), tutoring.subjectNames(), tutoring.getStudentName());
        return new ParentTutoringResponse(tutoring.getStatus(), header, plan(tutoring), info(tutoring, today),
                upcoming(tutoring, today), homeworkConsent(tutoring, today));
    }

    // 학생 링크 토큰으로 선생님 · 과목 · 학생과 다가오는 수업을 돌려준다. 처음 열면 초대 수락으로 처리한다 (#167).
    @Transactional
    public StudentTutoringResponse getForStudent(String linkToken) {
        Participant student = participantLinkService.resolveStudent(linkToken);
        participantLinkService.acceptInvite(student);

        Tutoring tutoring = student.getTutoring();
        return StudentTutoringResponse.builder()
                .tutoringStatus(tutoring.getStatus())
                .header(new ParentTutoringResponse.Header(
                        tutoring.getTeacher().getName(), tutoring.subjectNames(), tutoring.getStudentName()))
                .upcoming(upcoming(tutoring, LocalDate.now(clock)))
                .build();
    }

    private ParentTutoringResponse.Info info(Tutoring tutoring, LocalDate today) {
        List<ParentTutoringResponse.Schedule> schedules = tutoringScheduleRepository
                .findEffectiveIn(List.of(tutoring.getId()), today, today).stream()
                .sorted(Comparator.comparing(TutoringSchedule::getDayOfWeek)
                        .thenComparing(TutoringSchedule::getStartTime))
                .map(schedule -> new ParentTutoringResponse.Schedule(schedule.getDayOfWeek(),
                        schedule.getStartTime(), schedule.getEndTime()))
                .toList();
        List<ParentTutoringResponse.TextbookItem> textbooks = textbookRepository
                .findAllByTutoringIdOrderById(tutoring.getId()).stream()
                .filter(textbook -> textbook.getEndedAt() == null)
                .map(Textbook::getName)
                .map(ParentTutoringResponse.TextbookItem::new)
                .toList();

        // 진행 중 사이클에 적용되는 정책. 과외 만들기가 1사이클 정책을 항상 만들므로 없으면 버그다.
        int currentCycleNo = lessonCalendar.timelines(List.of(tutoring)).get(tutoring.getId()).currentCycleNo();
        TutoringPolicy policy = TutoringPolicies
                .applicableTo(tutoringPolicyRepository.findAllByTutoringId(tutoring.getId()), currentCycleNo)
                .orElseThrow(() -> new ProjectException(GeneralErrorCode.INTERNAL_SERVER_ERROR));

        return new ParentTutoringResponse.Info(schedules, textbooks, policy.getSettlementSessionCnt(),
                policy.getPaymentTiming());
    }

    // 다가오는 수업 0~1건 + 오늘부터 8주 안의 공유 일정. 날짜 순이고 같은 날이면 수업이 먼저다 (L-07 다가오는 일정).
    private List<ParentTutoringResponse.Upcoming> upcoming(Tutoring tutoring, LocalDate today) {
        // 종료 과외는 빈 배열. lessonsOf는 저장 행(종료 전에 잡은 보강 등)을 과외 기간과 상관없이 돌려주므로 먼저 끊는다.
        if (tutoring.getStatus() == TutoringStatus.ENDED) {
            return List.of();
        }
        List<ParentTutoringResponse.Upcoming> items = new ArrayList<>();
        nextLesson(tutoring, today).ifPresent(items::add);
        teacherEventRepository.findSharedIn(tutoring.getId(), today, today.plusDays(LESSON_SEARCH_DAYS)).stream()
                .map(event -> ParentTutoringResponse.Upcoming.sharedEvent(event.getEventDate(), event.getCategory()))
                .forEach(items::add);
        // 정렬이 안정적이라 같은 날짜면 먼저 넣은 수업이 앞에 남는다.
        items.sort(Comparator.comparing(ParentTutoringResponse.Upcoming::date));
        return items;
    }

    // 지금 이후 첫 예정 회차 1건. 그 회차가 과외의 맨 첫 회차면 FIRST_LESSON.
    private Optional<ParentTutoringResponse.Upcoming> nextLesson(Tutoring tutoring, LocalDate today) {
        LocalDateTime now = LocalDateTime.now(clock);
        Optional<LessonSlot> next = heldLessons(tutoring, today).filter(slot -> isAfter(slot, now)).findFirst();
        if (next.isEmpty()) {
            return Optional.empty();
        }
        LessonSlot slot = next.get();
        LessonSlot first = heldLessons(tutoring, tutoring.getCreatedAt().toLocalDate()).findFirst().orElse(slot);
        boolean isFirst = first.date().equals(slot.date()) && Objects.equals(first.startTime(), slot.startTime());
        return Optional.of(new ParentTutoringResponse.Upcoming(
                isFirst ? UpcomingType.FIRST_LESSON : UpcomingType.NEXT_LESSON, slot.date(), slot.startTime()));
    }

    // from부터 8주 안의 휴강이 아닌 회차 (날짜 · 시각 순)
    private Stream<LessonSlot> heldLessons(Tutoring tutoring, LocalDate from) {
        return lessonCalendar.lessonsOf(List.of(tutoring), from, from.plusDays(LESSON_SEARCH_DAYS)).stream()
                .filter(slot -> slot.status() != SessionStatus.CANCELED);
    }

    // 오늘 이미 시작한 수업은 다가오는 수업이 아니다. 시각이 없는 오늘 회차도 빼고 본다.
    private boolean isAfter(LessonSlot slot, LocalDateTime now) {
        if (slot.date().isAfter(now.toLocalDate())) {
            return true;
        }
        return slot.date().equals(now.toLocalDate())
                && slot.startTime() != null && slot.startTime().isAfter(now.toLocalTime());
    }

    // 현재 학년 초1~중2 + 번호 있는 학생이면 칸을 보인다. 학년 '기타'(0)는 나이를 알 수 없어 숨긴다.
    private ParentTutoringResponse.HomeworkConsent homeworkConsent(Tutoring tutoring, LocalDate today) {
        Optional<Participant> student = participantRepository
                .findByTutoringIdAndRoleAndRemovedAtIsNull(tutoring.getId(), ParticipantRole.STUDENT);
        boolean visible = needsGuardianConsent(student, tutoring, today);
        boolean agreed = student.map(Participant::getGuardianConsentAt).isPresent();
        return new ParentTutoringResponse.HomeworkConsent(visible, agreed);
    }

    // 학부모가 링크(L-07)에서 자녀 숙제 알림에 동의한다. 동의 칸이 보이는 과외만 된다 (#125).
    @Transactional
    public GuardianConsentResponse agreeGuardianConsent(String linkToken) {
        Participant parent = participantLinkService.resolveParent(linkToken);
        Tutoring tutoring = parent.getTutoring();
        // 두 학부모가 동시에 동의해도 처음 동의만 남도록 학생 행을 잠근 뒤 읽는다.
        Optional<Participant> student = participantRepository
                .findActiveByTutoringIdAndRoleForUpdate(tutoring.getId(), ParticipantRole.STUDENT);
        if (!needsGuardianConsent(student, tutoring, LocalDate.now(clock))) {
            throw new TutoringException(TutoringErrorCode.GUARDIAN_CONSENT_NOT_NEEDED);
        }

        Participant consented = student.get();
        consented.agreeGuardianConsent(parent, LocalDateTime.now(clock));

        // 보호자가 동의하면 학생 초대도 수락으로 본다.
        participantLinkService.acceptInvite(consented);
        log.info("[보호자 동의] tutoringId={}, participantId={}", tutoring.getId(), parent.getId());

        return GuardianConsentResponse.builder()
                .agreed(true)
                .agreedAt(consented.getGuardianConsentAt())
                .build();
    }

    // 현재 학년 초1~중2이고 번호 있는 학생이면 동의 칸을 보인다. 학년 '기타'(0)는 나이를 알 수 없어 숨긴다.
    private boolean needsGuardianConsent(Optional<Participant> student, Tutoring tutoring, LocalDate today) {
        int grade = GradeLabel.currentLevel(tutoring.getGradeLevel(), tutoring.getGradeSchoolYear(), today);
        return student.map(Participant::getPhone).isPresent()
                && grade >= 1 && grade <= HOMEWORK_CONSENT_MAX_GRADE;
    }

    /***
     * 함수 기능: 커리큘럼으로 만든 과외면 수업 계획서를 만든다 (L-07 '초대 페이지 겸용', 9.2.5). 아니면 null.
     *          수정 표시는 학부모가 볼 수 있게 된 뒤에 고친 경우만이다. 과외를 만든 시각과 커리큘럼을 과외로 넘긴 시각 중
     *          나중을 기준으로 한다 (기존 과외에 연결하면 과외 생성이 훨씬 앞선다, 7.2.3).
     */
    private ParentTutoringResponse.Plan plan(Tutoring tutoring) {
        Optional<Curriculum> found = curriculumRepository.findByTutoringId(tutoring.getId())
                .filter(curriculum -> curriculum.getDeletedAt() == null && curriculum.isGenerated());
        if (found.isEmpty()) {
            return null;
        }
        Curriculum curriculum = found.get();
        String main = curriculum.getTextbooks().stream()
                .filter(textbook -> textbook.getRole() == CurriculumTextbookRole.MAIN_CANDIDATE && textbook.isSelected())
                .map(CurriculumTextbook::getName)
                .findFirst().orElse(null);
        String sub = curriculum.getTextbooks().stream()
                .filter(textbook -> textbook.getRole() == CurriculumTextbookRole.SUB)
                .map(CurriculumTextbook::getName)
                .findFirst().orElse(null);
        LocalDateTime editedAt = curriculum.getContentUpdatedAt();
        LocalDateTime visibleFrom = tutoring.getCreatedAt();
        if (curriculum.getHandedOffAt() != null && curriculum.getHandedOffAt().isAfter(visibleFrom)) {
            visibleFrom = curriculum.getHandedOffAt();
        }
        if (editedAt != null && !editedAt.isAfter(visibleFrom)) {
            editedAt = null;
        }
        return new ParentTutoringResponse.Plan(
                curriculum.getConsultStudent().getPeriodLabel(),
                curriculum.getConsultStudent().getFrequencyLabel(),
                curriculum.getTotalWeeks() * curriculum.getLessonsPerWeek(),
                curriculum.getGoal(),
                new ParentTutoringResponse.PlanTextbooks(main, sub),
                curriculum.getStages().stream()
                        .map(stage -> new ParentTutoringResponse.PlanStage(stage.getSortOrder(), stage.getPeriodLabel(),
                                stage.getName(), stage.getContent()))
                        .toList(),
                teacherIntro(tutoring.getTeacher()),
                editedAt);
    }

    // 소개서 '한 줄 소개'(HEADLINE). 소개서 전문은 유료라 결제 승인 전에는 학부모에게도 보내지 않는다.
    private String teacherIntro(TeacherProfile teacher) {
        if (!teacher.isIntroUnlocked()) {
            return null;
        }
        return teacherIntroRepository.findByTeacherId(teacher.getId())
                .flatMap(intro -> intro.findSection(IntroSectionKey.HEADLINE))
                .map(TeacherIntroSection::getBody)
                .orElse(null);
    }
}
