package com.sudam.domain.user.service;

import com.sudam.domain.consult.repository.ConsultStudentRepository;
import com.sudam.domain.curriculum.repository.CurriculumRepository;
import com.sudam.domain.intro.repository.TeacherIntroInputDraftRepository;
import com.sudam.domain.intro.repository.TeacherIntroRepository;
import com.sudam.domain.invoice.entity.Invoice;
import com.sudam.domain.invoice.enums.InvoiceStatus;
import com.sudam.domain.invoice.repository.InvoiceRepository;
import com.sudam.domain.payment.dto.response.PaymentSummary;
import com.sudam.domain.payment.enums.IntroState;
import com.sudam.domain.payment.enums.SubscriptionState;
import com.sudam.domain.payment.service.PaymentSummaryReader;
import com.sudam.domain.push.repository.PushTokenRepository;
import com.sudam.domain.schedule.repository.CalendarSubscriptionRepository;
import com.sudam.domain.share.enums.ShareStatus;
import com.sudam.domain.share.repository.LinkShareRepository;
import com.sudam.domain.tutoring.repository.TutoringDraftRepository;
import com.sudam.domain.user.dto.request.AgreeTermsRequest;
import com.sudam.domain.user.dto.request.SaveProfileRequest;
import com.sudam.domain.user.dto.response.MeResponse;
import com.sudam.domain.user.dto.response.ProfileCreateResponse;
import com.sudam.domain.user.dto.response.ProfileUpdateResponse;
import com.sudam.domain.user.dto.response.SettingsResponse;
import com.sudam.domain.user.dto.response.TermsAgreementResponse;
import com.sudam.domain.user.dto.response.WithdrawalCheckResponse;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.entity.Terms;
import com.sudam.domain.user.entity.User;
import com.sudam.domain.user.entity.UserTermsAgreement;
import com.sudam.domain.user.enums.Provider;
import com.sudam.domain.user.enums.Subject;
import com.sudam.domain.user.enums.TermsCode;
import com.sudam.domain.user.enums.UserStatus;
import com.sudam.domain.user.event.UserWithdrawnEvent;
import com.sudam.domain.user.exception.UserException;
import com.sudam.domain.user.exception.code.UserErrorCode;
import com.sudam.domain.user.repository.TeacherProfileRepository;
import com.sudam.domain.user.repository.TermsRepository;
import com.sudam.domain.user.repository.UserRepository;
import com.sudam.domain.user.repository.UserTermsAgreementRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BinaryOperator;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserService {

    private final UserRepository userRepository;
    private final TermsRepository termsRepository;
    private final UserTermsAgreementRepository userTermsAgreementRepository;
    private final TeacherProfileRepository teacherProfileRepository;
    private final PaymentSummaryReader paymentSummaryReader;
    private final TutoringDraftRepository tutoringDraftRepository;
    private final TeacherIntroRepository teacherIntroRepository;
    private final TeacherIntroInputDraftRepository teacherIntroInputDraftRepository;
    private final CalendarSubscriptionRepository calendarSubscriptionRepository;
    private final ConsultStudentRepository consultStudentRepository;
    private final CurriculumRepository curriculumRepository;
    private final WithdrawalDataPurger withdrawalDataPurger;
    private final InvoiceRepository invoiceRepository;
    private final LinkShareRepository linkShareRepository;
    private final PushTokenRepository pushTokenRepository;
    private final ApplicationEventPublisher eventPublisher;

    /***
     * 함수 기능: 소셜 공급자 정보로 회원을 조회하고, 없으면 선생님으로 가입시킨다.
     * @param provider 소셜 공급자
     * @param providerId 공급자가 부여한 회원 식별자
     * @param email 공급자가 제공한 이메일
     * @return 조회되거나 새로 저장된 회원
     */
    @Transactional
    public User findOrCreate(Provider provider, String providerId, String email) {
        return userRepository.findByProviderAndProviderId(provider, providerId)
                .orElseGet(() -> userRepository.save(User.createTeacher(provider, providerId, email)));
    }

    /***
     * 함수 기능: 회원을 탈퇴 처리한다. 토큰 폐기는 호출하는 쪽에서 따로 맡는다.
     *          카카오 연결 끊기는 커밋 뒤 UserWithdrawnListener가 맡는다 (실패해도 탈퇴는 유지).
     * @param userId 탈퇴할 회원 식별자
     * @throws UserException 해당 회원이 없는 경우
     */
    @Transactional
    public void withdraw(Long userId) {
        User user = findUser(userId);
        // 탈퇴가 provider_id를 비우므로 비우기 전 값을 담아 둔다. 카카오 연결 끊기는 커밋 뒤 리스너가 부른다.
        eventPublisher.publishEvent(new UserWithdrawnEvent(userId, user.getProvider(), user.getProviderId()));
        user.withdraw();
        // 과외 임시 저장에는 학부모 · 학생 연락처가 들어 있어 행을 지운다 (1.2.3).
        tutoringDraftRepository.deleteByTeacherId(userId);
        // 소개서와 작성 중이던 입력에는 학교 · 전공과 경험이 들어 있어 함께 지운다.
        teacherIntroInputDraftRepository.deleteByTeacherId(userId);
        teacherIntroRepository.deleteSectionsByTeacherId(userId);
        teacherIntroRepository.deleteByTeacherId(userId);
        // 커리큘럼은 상담 학생을 가리키므로 먼저 지운다 (단계 · 교재 → 커리큘럼). 쓴 이용권 기록은 결제 이력이라 남긴다.
        curriculumRepository.deleteStagesByTeacherId(userId);
        curriculumRepository.deleteTextbooksByTeacherId(userId);
        curriculumRepository.deleteByTeacherId(userId);
        // 상담 학생 정보에는 학생 이름과 상담 메모가 들어 있어 함께 지운다.
        consultStudentRepository.deleteByTeacherId(userId);
        // 캘린더 피드에는 학생 이름과 수업 일정이 들어 있어 구독 주소를 모두 폐기한다.
        calendarSubscriptionRepository.revokeAllByTeacherId(userId);
        // 모든 기기의 푸시 토큰을 지운다.
        pushTokenRepository.deleteAllByUserId(userId);
        // 과외 · 수업 기록 · 학부모 · 학생 연락처를 파기하고 학부모 링크 · 피드를 바로 닫는다 (T-39).
        withdrawalDataPurger.purge(userId);
        log.info("[회원 탈퇴 완료]");
    }

    /***
     * 함수 기능: 탈퇴 시트(T-39) 경고 박스에 쓸 값을 계산한다. 입금 확인 대기 청구는 탈퇴하면 학부모 링크의
     *          [입금했어요]와 함께 사라지고, 수담 결제 · 이용권은 환불되지 않으므로 탈퇴 전에 알린다.
     *          프로필이 없으면(온보딩 중) 결제 상태는 모두 false다.
     * @param userId 회원 식별자
     * @return 입금 확인 대기 청구 목록과 결제 · 구독 · 이용권 상태
     */
    public WithdrawalCheckResponse getWithdrawalCheck(Long userId) {
        List<WithdrawalCheckResponse.PendingConfirm> pendingConfirms = invoiceRepository
                .findAllOfTeacherByStatusIn(userId, List.of(InvoiceStatus.CONFIRM_REQUESTED)).stream()
                .sorted(Comparator.comparing(Invoice::getConfirmRequestedAt,
                        Comparator.nullsLast(Comparator.naturalOrder())).thenComparing(Invoice::getId))
                .map(invoice -> new WithdrawalCheckResponse.PendingConfirm(invoice.getId(),
                        invoice.getTutoring().getId(), invoice.getTutoring().getStudentName(), invoice.balance()))
                .toList();

        Optional<PaymentSummary> payment = teacherProfileRepository.findById(userId)
                .map(paymentSummaryReader::summarize);
        boolean hasPendingPayment = payment
                .map(summary -> summary.intro().status() == IntroState.PENDING
                        || summary.passes().hasPendingRequest()
                        || summary.subscription().hasPendingRequest())
                .orElse(false);
        // 유예 기간(GRACE)도 아직 쓰고 있는 구독이다.
        boolean hasActiveSubscription = payment
                .map(summary -> summary.subscription().status() == SubscriptionState.ACTIVE
                        || summary.subscription().status() == SubscriptionState.GRACE)
                .orElse(false);
        boolean hasAvailablePass = payment.map(summary -> summary.passes().availableCount() > 0).orElse(false);

        return new WithdrawalCheckResponse(pendingConfirms.size(), pendingConfirms, hasPendingPayment,
                hasActiveSubscription, hasAvailablePass);
    }

    /***
     * 함수 기능: 로그인한 회원의 역할·이름·온보딩 상태를 조회한다. 상태는 저장하지 않고 계산한다.
     * @param userId 회원 식별자
     * @return 역할, 프로필 이름(없으면 null), 온보딩 상태
     */
    public MeResponse getMe(Long userId) {
        User user = findUser(userId);
        Optional<TeacherProfile> profile = teacherProfileRepository.findById(userId);
        UserStatus status = resolveStatus(userId, profile);

        return new MeResponse(user.getRole(), profile.map(TeacherProfile::getName).orElse(null), status);
    }

    /***
     * 함수 기능: 요청한 약관 코드마다 현재 시행 중인 최신 버전에 동의한 것으로 기록한다.
     *          이미 같은 버전에 동의했으면 행을 새로 만들지 않고 기존 동의 시각을 그대로 돌려준다.
     * @param userId 회원 식별자
     * @param request 동의한 약관 코드 목록
     * @return 코드별 동의 시각
     * @throws UserException 현재 시행 중인 필수 약관 코드가 하나라도 빠진 경우 (저장 전에 검사하므로 부분 저장 없음)
     */
    @Transactional
    public TermsAgreementResponse agreeTerms(Long userId, AgreeTermsRequest request) {

        // 요청 코드(중복 제거)와 현재 시행 중인 약관(코드별 최신 버전)
        Set<TermsCode> requested = EnumSet.copyOf(request.termsCodes());
        Map<TermsCode, Terms> current = currentTerms();

        // 필수 약관이 하나라도 빠지면 저장 전에 거부한다
        boolean requiredMissing = current.values().stream()
                .anyMatch(terms -> terms.isRequired() && !requested.contains(terms.getCode()));
        if (requiredMissing) {
            throw new UserException(UserErrorCode.REQUIRED_TERMS_MISSING);
        }

        // 요청 코드에 해당하는 약관 행과, 그중 이미 동의한 행(terms_id 기준)
        List<Terms> targets = requested.stream().map(current::get).filter(Objects::nonNull).toList();
        Map<Long, UserTermsAgreement> existing = userTermsAgreementRepository.findByUserIdAndTermsIn(userId, targets)
                .stream()
                .collect(Collectors.toMap(agreement -> agreement.getTerms().getId(), Function.identity()));

        // 동의 행이 없는 약관만 새로 저장하고, 있는 것은 그대로 쓴다 (멱등)
        User user = findUser(userId);
        List<UserTermsAgreement> agreements = new ArrayList<>();
        for (Terms terms : targets) {
            UserTermsAgreement agreement = existing.get(terms.getId());
            if (agreement == null) {
                agreement = userTermsAgreementRepository.save(UserTermsAgreement.agree(user, terms));
            }
            agreements.add(agreement);
        }

        log.info("[약관 동의] termsCodes={}", requested);
        return TermsAgreementResponse.from(agreements);
    }

    /***
     * 함수 기능: 프로필(이름 · 과목)을 등록한다.
     * @throws UserException 이미 프로필이 있거나, OTHER를 골랐는데 기타 과목명이 없는 경우
     */
    @Transactional
    public ProfileCreateResponse createProfile(Long userId, SaveProfileRequest request) {
        if (teacherProfileRepository.existsById(userId)) {
            throw new UserException(UserErrorCode.PROFILE_ALREADY_EXISTS);
        }

        User user = findUser(userId);
        TeacherProfile profile = teacherProfileRepository.save(
                TeacherProfile.create(user, request.name(), request.subjects(), subjectOtherOf(request)));

        // 이름 · 과목은 남기지 않는다.
        log.info("[프로필 등록]");
        return new ProfileCreateResponse(profile.getCreatedAt());
    }

    /***
     * 함수 기능: 프로필(이름 · 과목)을 전체 교체한다.
     * @throws UserException 프로필이 없거나, OTHER를 골랐는데 기타 과목명이 없는 경우
     */
    @Transactional
    public ProfileUpdateResponse updateProfile(Long userId, SaveProfileRequest request) {
        TeacherProfile profile = findProfile(userId);
        profile.update(request.name(), request.subjects(), subjectOtherOf(request));

        teacherProfileRepository.flush();

        return new ProfileUpdateResponse(profile.getUpdatedAt());
    }

    /***
     * 함수 기능: 설정 화면 정보를 조회한다. 알림의 발송 건수는 공유 기록, 알림 상태는 푸시 토큰에서 읽는다.
     * @throws UserException 프로필이 없는 경우
     */
    public SettingsResponse getSettings(Long userId) {
        TeacherProfile profile = findProfile(userId);
        SettingsResponse.Notification notification = SettingsResponse.Notification.builder()
                .sentCount(Math.toIntExact(linkShareRepository.countByTeacherIdAndStatusIn(
                        userId, EnumSet.of(ShareStatus.SENT, ShareStatus.VIEWED))))
                .pushEnabled(pushTokenRepository.existsByUserIdAndRevokedAtIsNull(userId))
                .build();
        return SettingsResponse.from(profile, profile.getUser().getProvider(), paymentSummaryReader.summarize(profile),
                notification);
    }

    // 온보딩 상태 = 필수 약관 전부 동의 여부 → 프로필 존재 여부 → 가입 단계 선택 여부 순으로 판단한다.
    private UserStatus resolveStatus(Long userId, Optional<TeacherProfile> profile) {

        // 동의가 필수인 약관 목록을 가져온다.
        List<Terms> required = currentTerms().values().stream().filter(Terms::isRequired).toList();
        // 위 약관 목록 중 회원이 동의한 갯수를 센다.
        int agreedCount = userTermsAgreementRepository.findByUserIdAndTermsIn(userId, required).size();

        // 요구하는 동의 약관보다 회원의 동의 약관이 적다면 -> 필수인 약관을 동의하지 않은 것으로 판단.
        if (agreedCount < required.size()) {
            return UserStatus.TERMS_REQUIRED;
        }
        if (profile.isEmpty()) {
            return UserStatus.PROFILE_REQUIRED;
        }
        // 가입 마지막 단계(1.1.5)를 아직 고르지 않았다.
        if (profile.get().getOnboardingStage() == null) {
            return UserStatus.STAGE_REQUIRED;
        }
        return UserStatus.ACTIVE;
    }

    // 시행 중인 약관을 code별 최신 version 하나로 줄인다.
    private Map<TermsCode, Terms> currentTerms() {
        return termsRepository.findByEffectiveAtLessThanEqual(LocalDateTime.now()).stream()
                .collect(Collectors.toMap(Terms::getCode, Function.identity(),
                        BinaryOperator.maxBy(Comparator.comparingInt(Terms::getVersion))));
    }

    // OTHER가 없으면 기타 과목명은 무시하고 null, 있으면 필수다.
    private String subjectOtherOf(SaveProfileRequest request) {
        if (!request.subjects().contains(Subject.OTHER)) {
            return null;
        }
        if (!StringUtils.hasText(request.subjectOther())) {
            throw new UserException(UserErrorCode.SUBJECT_OTHER_REQUIRED);
        }
        return request.subjectOther().trim();
    }

    private User findUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new UserException(UserErrorCode.USER_NOT_FOUND));
    }

    private TeacherProfile findProfile(Long userId) {
        return teacherProfileRepository.findById(userId)
                .orElseThrow(() -> new UserException(UserErrorCode.PROFILE_NOT_FOUND));
    }
}
