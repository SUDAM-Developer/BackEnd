package com.sudam.domain.onboarding.service;

import com.sudam.domain.consult.entity.ConsultStudent;
import com.sudam.domain.consult.repository.ConsultStudentRepository;
import com.sudam.domain.curriculum.entity.Curriculum;
import com.sudam.domain.curriculum.repository.CurriculumRepository;
import com.sudam.domain.intro.entity.TeacherIntro;
import com.sudam.domain.intro.enums.IntroFillStatus;
import com.sudam.domain.intro.enums.IntroSectionKey;
import com.sudam.domain.intro.repository.TeacherIntroRepository;
import com.sudam.domain.onboarding.dto.response.OnboardingResponse;
import com.sudam.domain.onboarding.dto.response.OnboardingResponse.Card;
import com.sudam.domain.onboarding.dto.response.OnboardingResponse.IntroCard;
import com.sudam.domain.onboarding.dto.response.OnboardingResponse.Pass;
import com.sudam.domain.onboarding.dto.response.OnboardingResponse.Step;
import com.sudam.domain.onboarding.dto.response.OnboardingResponse.Target;
import com.sudam.domain.onboarding.enums.OnboardingScreen;
import com.sudam.domain.onboarding.exception.OnboardingException;
import com.sudam.domain.onboarding.exception.code.OnboardingErrorCode;
import com.sudam.domain.payment.config.PaymentProperties;
import com.sudam.domain.payment.dto.response.PaymentSummary;
import com.sudam.domain.payment.enums.CurriculumPassState;
import com.sudam.domain.payment.enums.IntroState;
import com.sudam.domain.payment.enums.PaymentProduct;
import com.sudam.domain.payment.service.PaymentSummaryReader;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.enums.OnboardingStage;
import com.sudam.domain.user.exception.UserException;
import com.sudam.domain.user.exception.code.UserErrorCode;
import com.sudam.domain.user.repository.TeacherProfileRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 가입 단계 선택(1.1.5)과 첫 과외 준비 상태(11.1.1 준비 카드 · 11.1.2 준비 중 홈 · 탭 잠금).
 * 단계 완료 · 잠금은 저장하지 않고 조회 때 계산한다 (ERD prep.md · account.md).
 *
 * <p>① 소개서는 무료 진단을 마치면(#209), ② 학생 정보는 커리큘럼을 받으면(#149), ③은 [이 커리큘럼으로 과외 만들기]를 누르면, ④는 커리큘럼으로 만든 과외가 저장되면(#151) 완료다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OnboardingService {

    static final int STEP_COUNT = 4;
    // ② 학생 정보 넣기 (0부터 센 순서)
    private static final int STUDENT_INFO_STEP = 1;
    private static final int CURRICULUM_STEP = 2;
    private static final int TUTORING_STEP = 3;

    private final TeacherProfileRepository teacherProfileRepository;
    private final TutoringRepository tutoringRepository;
    private final TeacherIntroRepository teacherIntroRepository;
    private final ConsultStudentRepository consultStudentRepository;
    private final PaymentSummaryReader paymentSummaryReader;
    private final PaymentProperties paymentProperties;
    private final Clock clock;
    private final CurriculumRepository curriculumRepository;

    /***
     * 함수 기능: 가입 마지막 단계를 저장하고 첫 과외 준비 상태를 돌려준다. 다시 고르면 덮어쓴다.
     * @throws UserException 프로필 없음(USER404_2)
     */
    @Transactional
    public OnboardingResponse chooseStage(Long teacherId, OnboardingStage stage) {
        TeacherProfile profile = teacherProfileRepository.findById(teacherId)
                .orElseThrow(() -> new UserException(UserErrorCode.PROFILE_NOT_FOUND));
        profile.chooseStage(stage);
        log.info("[가입 단계 선택] stage={}", stage);
        return toResponse(profile);
    }

    /***
     * 함수 기능: 첫 과외 준비 상태 (잠금 · 준비 카드 · 소개서 진단 카드 · 이용권).
     * @throws OnboardingException 프로필 없음(404_1)
     */
    public OnboardingResponse get(Long teacherId) {
        return toResponse(findProfile(teacherId));
    }

    /***
     * 함수 기능: 네 단계를 마친 준비 카드를 숨긴다 (✕). 다시 보이기는 없다.
     * @throws OnboardingException 프로필 없음(404_1) · 네 단계 전(409_1)
     */
    @Transactional
    public OnboardingResponse hidePrepCard(Long teacherId) {
        TeacherProfile profile = findProfile(teacherId);
        PaymentSummary payment = paymentSummaryReader.summarize(profile);
        if (completedCount(steps(profile, payment)) < STEP_COUNT) {
            throw new OnboardingException(OnboardingErrorCode.PREP_NOT_COMPLETED);
        }
        profile.hidePrepCard(LocalDateTime.now(clock));
        return toResponse(profile, payment);
    }

    private TeacherProfile findProfile(Long teacherId) {
        return teacherProfileRepository.findById(teacherId)
                .orElseThrow(() -> new OnboardingException(OnboardingErrorCode.TEACHER_PROFILE_NOT_FOUND));
    }

    private OnboardingResponse toResponse(TeacherProfile profile) {
        return toResponse(profile, paymentSummaryReader.summarize(profile));
    }

    private OnboardingResponse toResponse(TeacherProfile profile, PaymentSummary payment) {
        // 카드는 '첫 과외 준비'를 고른 선생님에게만, 숨기기 전까지 보인다 ('이미 과외 중'은 카드 없음).
        Card card = null;
        if (profile.getOnboardingStage() == OnboardingStage.PREPARING && !profile.isPrepCardHidden()) {
            List<Step> steps = steps(profile, payment);
            int completed = completedCount(steps);
            card = new Card(completed, completed == STEP_COUNT, steps);
        }
        return new OnboardingResponse(profile.getOnboardingStage(), profile.isTabsLocked(), card,
                introCard(profile, payment.intro().status()), pass(payment));
    }

    private List<Step> steps(TeacherProfile profile, PaymentSummary payment) {
        IntroState introState = payment.intro().status();
        Pass pass = pass(payment);
        boolean hasTutoring = tutoringRepository.findTopByTeacherIdAndDeletedAtIsNullOrderByIdDesc(profile.getId())
                .isPresent();

        // ② 커리큘럼을 받음 = 한 번이라도 생성에 성공한 커리큘럼 (ERD prep.md). 실패만 한 행은 세지 않는다.
        Long lastCurriculumId = curriculumRepository
                .findTopByTeacherIdAndGeneratedAtIsNotNullAndDeletedAtIsNullOrderByIdDesc(profile.getId())
                .map(Curriculum::getId)
                .orElse(null);

        // ③ [이 커리큘럼으로 과외 만들기]를 누름(과외로 만들었으면 넘긴 시각도 있다), ④ 커리큘럼으로 만든 과외가 저장됨 (11.1.1).
        boolean handedOff = curriculumRepository.existsByTeacherIdAndHandedOffAtIsNotNullAndDeletedAtIsNull(
                profile.getId());
        boolean tutoringFromCurriculum = curriculumRepository.existsByTeacherIdAndTutoringIsNotNullAndDeletedAtIsNull(
                profile.getId());
        // ④ 이동: 넘기기를 눌렀지만 과외를 저장하지 않은 커리큘럼이 있으면 과외 만들기를 다시 시작한다 (11.4.3 '중간에 나감').
        Long pendingHandoffId = hasTutoring ? null : curriculumRepository
                .findTopByTeacherIdAndHandedOffAtIsNotNullAndTutoringIsNullAndDeletedAtIsNullOrderByIdDesc(
                        profile.getId())
                .map(Curriculum::getId)
                .orElse(null);

        boolean[] done = {isIntroDone(profile, introState), lastCurriculumId != null, handedOff,
                tutoringFromCurriculum};
        String[] subtitles = {
                introSubtitle(introState),
                pass == null ? "학생을 찾으면 상담에서 들은 내용으로"
                        : "학생 문의가 오면 · 이용권 " + pass.expiresAt().getMonthValue() + "월 "
                        + pass.expiresAt().getDayOfMonth() + "일까지",
                "교재, 수업 횟수, 기간별 진도",
                "운영 방식 유형 확인, 학부모님 초대"};
        OnboardingScreen[] screens = {
                introScreen(introState),
                OnboardingScreen.STUDENT_INFO,
                lastCurriculumId != null ? OnboardingScreen.CURRICULUM : OnboardingScreen.STUDENT_INFO,
                tutoringStepScreen(hasTutoring, pendingHandoffId, lastCurriculumId)};

        int highlight = highlightIndex(done, introState);
        List<Step> steps = new ArrayList<>();
        // ② 학생 정보는 마지막으로 넣은 상담 학생을 다시 연다 (없으면 빈 화면).
        Long lastConsultStudentId = consultStudentRepository
                .findTopByTeacherIdAndDeletedAtIsNullOrderByIdDesc(profile.getId())
                .map(ConsultStudent::getId)
                .orElse(null);
        for (int i = 0; i < STEP_COUNT; i++) {
            Target target;
            if (i == STUDENT_INFO_STEP) {
                target = Target.consultStudent(screens[i], lastConsultStudentId);
            } else if (i == CURRICULUM_STEP && lastCurriculumId != null) {
                // ③ 커리큘럼 받기: 커리큘럼이 있으면 그 커리큘럼(T-27), 없으면 학생 정보(T-26).
                target = Target.curriculum(lastCurriculumId);
            } else if (i == CURRICULUM_STEP) {
                target = Target.consultStudent(screens[i], lastConsultStudentId);
            } else if (i == TUTORING_STEP && pendingHandoffId != null) {
                target = Target.curriculum(screens[i], pendingHandoffId);
            } else if (i == TUTORING_STEP && screens[i] == OnboardingScreen.CURRICULUM) {
                target = Target.curriculum(lastCurriculumId);
            } else if (i == TUTORING_STEP && screens[i] == OnboardingScreen.STUDENT_INFO) {
                target = Target.consultStudent(screens[i], lastConsultStudentId);
            } else {
                target = Target.of(screens[i]);
            }
            steps.add(new Step(i + 1, done[i], i == highlight, subtitles[i], target));
        }
        return List.copyOf(steps);
    }

    // ① 무료 진단을 마쳤으면 완료다 (HI-FI T-29 '저장O / 입금안함' 1/4). 묶음 결제 대기는 진단 없이도 생길 수 있어 진단했는지 따로 본다.
    private boolean isIntroDone(TeacherProfile profile, IntroState state) {
        return switch (state) {
            case NONE -> false;
            case PENDING -> teacherIntroRepository.existsByTeacherIdAndDiagnosedAtIsNotNull(profile.getId());
            case DIAGNOSED, UNLOCKED -> true;
        };
    }

    // 강조는 아직 안 한 첫 단계 하나 (순서대로 하지 않아도 된다). ①은 진단을 마쳐도 전문이 열릴 때까지 강조한다. 모두 마쳤으면 -1.
    private static int highlightIndex(boolean[] done, IntroState introState) {
        for (int i = 0; i < STEP_COUNT; i++) {
            if (!done[i]) {
                return introState == IntroState.UNLOCKED ? i : 0;
            }
        }
        return -1;
    }

    // ④ 과외 만들기: 과외가 있으면 학생 탭, 넘기기만 눌렀으면 과외 만들기 다시 시작, 커리큘럼만 있으면 그 커리큘럼, 없으면 학생 정보.
    private static OnboardingScreen tutoringStepScreen(boolean hasTutoring, Long pendingHandoffId, Long lastCurriculumId) {
        if (hasTutoring) {
            return OnboardingScreen.STUDENT_TAB;
        }
        if (pendingHandoffId != null) {
            return OnboardingScreen.TUTORING_FROM_CURRICULUM;
        }
        return lastCurriculumId != null ? OnboardingScreen.CURRICULUM : OnboardingScreen.STUDENT_INFO;
    }

    private static int completedCount(List<Step> steps) {
        return (int) steps.stream().filter(Step::done).count();
    }

    private static String introSubtitle(IntroState state) {
        return switch (state) {
            case NONE -> "무료 진단과 미리보기부터";
            case DIAGNOSED, PENDING -> "진단 결과 보기 · 전문은 결제 후";
            case UNLOCKED -> "소개서 전문 열림 · 다시 보기, 복사";
        };
    }

    private static OnboardingScreen introScreen(IntroState state) {
        return switch (state) {
            case NONE -> OnboardingScreen.INTRO_INPUT;
            case DIAGNOSED, PENDING -> OnboardingScreen.INTRO_PREVIEW;
            case UNLOCKED -> OnboardingScreen.INTRO_FULL;
        };
    }

    // 진단했고 아직 전문이 열리지 않았을 때만 (T-29 '소개서 진단 결과를 저장해 뒀어요').
    private IntroCard introCard(TeacherProfile profile, IntroState state) {
        if (state != IntroState.DIAGNOSED && state != IntroState.PENDING) {
            return null;
        }
        // 묶음 결제 대기는 진단 없이도 생길 수 있어서, 진단한 소개서가 있을 때만 카드를 만든다.
        return teacherIntroRepository.findByTeacherId(profile.getId())
                .filter(TeacherIntro::isDiagnosed)
                .map(intro -> new IntroCard(state,
                        (int) intro.getSections().stream()
                                .filter(section -> section.getFillStatus() == IntroFillStatus.FILLED).count(),
                        IntroSectionKey.values().length,
                        paymentProperties.priceOf(PaymentProduct.BUNDLE)))
                .orElse(null);
    }

    // 쓸 수 있는 이용권 중 만료가 가장 가까운 것 (목록은 만료가 가까운 순).
    private static Pass pass(PaymentSummary payment) {
        return payment.passes().items().stream()
                .filter(item -> item.status() == CurriculumPassState.AVAILABLE)
                .findFirst()
                .map(item -> new Pass(item.passId(), item.expiresAt()))
                .orElse(null);
    }
}
