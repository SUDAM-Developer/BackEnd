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
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.repository.TutoringDraftRepository;
import com.sudam.domain.user.dto.request.AgreeTermsRequest;
import com.sudam.domain.user.dto.request.SaveProfileRequest;
import com.sudam.domain.user.dto.response.MeResponse;
import com.sudam.domain.user.dto.response.SettingsResponse;
import com.sudam.domain.user.dto.response.TermsAgreementResponse;
import com.sudam.domain.user.dto.response.WithdrawalCheckResponse;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.entity.Terms;
import com.sudam.domain.user.entity.User;
import com.sudam.domain.user.entity.UserTermsAgreement;
import com.sudam.domain.user.enums.Provider;
import com.sudam.domain.user.enums.Role;
import com.sudam.domain.user.enums.OnboardingStage;
import com.sudam.domain.user.enums.Subject;
import com.sudam.domain.user.enums.TermsCode;
import com.sudam.domain.user.enums.UserStatus;
import com.sudam.domain.user.event.UserWithdrawnEvent;
import com.sudam.domain.user.exception.UserException;
import com.sudam.domain.user.repository.TeacherProfileRepository;
import com.sudam.domain.user.repository.TermsRepository;
import com.sudam.domain.user.repository.UserRepository;
import com.sudam.domain.user.repository.UserTermsAgreementRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.mockito.quality.Strictness;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.withSettings;

@ExtendWith(MockitoExtension.class)
@DisplayName("UserService 온보딩(내 정보 · 약관 동의 · 프로필)")
class UserServiceTest {

    private static final Long USER_ID = 1L;
    private static final List<TermsCode> ALL_CODES = List.of(TermsCode.SERVICE, TermsCode.PRIVACY, TermsCode.CONTACT);

    @Mock
    private UserRepository userRepository;
    @Mock
    private TermsRepository termsRepository;
    @Mock
    private UserTermsAgreementRepository userTermsAgreementRepository;
    @Mock
    private TeacherProfileRepository teacherProfileRepository;
    @Mock
    private TutoringDraftRepository tutoringDraftRepository;
    @Mock
    private TeacherIntroRepository teacherIntroRepository;
    @Mock
    private TeacherIntroInputDraftRepository teacherIntroInputDraftRepository;
    @Mock
    private CalendarSubscriptionRepository calendarSubscriptionRepository;
    @Mock
    private ConsultStudentRepository consultStudentRepository;

    @Mock
    private CurriculumRepository curriculumRepository;

    @Mock
    private WithdrawalDataPurger withdrawalDataPurger;

    @Mock
    private InvoiceRepository invoiceRepository;

    @Mock
    private PaymentSummaryReader paymentSummaryReader;

    @Mock
    private LinkShareRepository linkShareRepository;

    @Mock
    private PushTokenRepository pushTokenRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private UserService userService;

    private User user;
    private Terms service;
    private Terms privacy;
    private Terms contact;

    @BeforeEach
    void setUp() {
        user = User.createTeacher(Provider.KAKAO, "kakao-1", "teacher@sudam.app");
        service = terms(1L, TermsCode.SERVICE, 1);
        privacy = terms(2L, TermsCode.PRIVACY, 1);
        contact = terms(3L, TermsCode.CONTACT, 1);
    }

    // Terms는 시드 전용이라 생성자가 없다. 테스트마다 쓰는 getter가 달라 이 목만 LENIENT로 둔다.
    private Terms terms(long id, TermsCode code, int version) {
        Terms terms = mock(Terms.class, withSettings().strictness(Strictness.LENIENT));
        given(terms.getId()).willReturn(id);
        given(terms.getCode()).willReturn(code);
        given(terms.getVersion()).willReturn(version);
        given(terms.isRequired()).willReturn(true);
        return terms;
    }

    // 현재 시행 중인 약관은 3개, 그중 회원이 동의한 약관 행만 돌려주도록 깔아 둔다.
    private void givenAgreed(Terms... agreed) {
        given(termsRepository.findByEffectiveAtLessThanEqual(any())).willReturn(List.of(service, privacy, contact));
        given(userTermsAgreementRepository.findByUserIdAndTermsIn(eq(USER_ID), anyCollection()))
                .willReturn(List.of(agreed).stream().map(t -> UserTermsAgreement.agree(user, t)).toList());
    }

    @Test
    @DisplayName("필수 약관에 하나라도 동의하지 않았으면 상태는 TERMS_REQUIRED이고 이름은 null이다")
    void 약관_미동의면_TERMS_REQUIRED() {
        // given
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(user));
        given(teacherProfileRepository.findById(USER_ID)).willReturn(Optional.empty());
        givenAgreed(service, privacy);

        // when
        MeResponse me = userService.getMe(USER_ID);

        // then
        assertThat(me.role()).isEqualTo(Role.TEACHER);
        assertThat(me.name()).isNull();
        assertThat(me.status()).isEqualTo(UserStatus.TERMS_REQUIRED);
    }

    @Test
    @DisplayName("필수 약관에 모두 동의했지만 프로필이 없으면 상태는 PROFILE_REQUIRED다")
    void 프로필_없으면_PROFILE_REQUIRED() {
        // given
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(user));
        given(teacherProfileRepository.findById(USER_ID)).willReturn(Optional.empty());
        givenAgreed(service, privacy, contact);

        // when
        MeResponse me = userService.getMe(USER_ID);

        // then
        assertThat(me.status()).isEqualTo(UserStatus.PROFILE_REQUIRED);
    }

    @Test
    @DisplayName("프로필은 있지만 가입 단계를 아직 고르지 않았으면 STAGE_REQUIRED다")
    void 단계_미선택이면_STAGE_REQUIRED() {
        // given
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(user));
        given(teacherProfileRepository.findById(USER_ID))
                .willReturn(Optional.of(TeacherProfile.create(user, "한서윤", List.of(Subject.MATH), null)));
        givenAgreed(service, privacy, contact);

        // when
        MeResponse me = userService.getMe(USER_ID);

        // then
        assertThat(me.status()).isEqualTo(UserStatus.STAGE_REQUIRED);
    }

    @Test
    @DisplayName("약관 동의 · 프로필 · 가입 단계가 모두 있으면 상태는 ACTIVE이고 프로필 이름을 돌려준다")
    void 프로필_있으면_ACTIVE() {
        // given
        TeacherProfile profile = TeacherProfile.create(user, "한서윤", List.of(Subject.MATH), null);
        profile.chooseStage(OnboardingStage.PREPARING);
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(user));
        given(teacherProfileRepository.findById(USER_ID)).willReturn(Optional.of(profile));
        givenAgreed(service, privacy, contact);

        // when
        MeResponse me = userService.getMe(USER_ID);

        // then
        assertThat(me.status()).isEqualTo(UserStatus.ACTIVE);
        assertThat(me.name()).isEqualTo("한서윤");
    }

    @Test
    @DisplayName("필수 약관이 빠진 동의 요청은 USER400_1이고 아무것도 저장하지 않는다")
    void 필수_약관_누락이면_저장_없이_예외() {
        // given
        given(termsRepository.findByEffectiveAtLessThanEqual(any())).willReturn(List.of(service, privacy, contact));
        AgreeTermsRequest request = new AgreeTermsRequest(List.of(TermsCode.SERVICE, TermsCode.PRIVACY));

        // when & then
        assertThatThrownBy(() -> userService.agreeTerms(USER_ID, request))
                .isInstanceOf(UserException.class)
                .extracting(e -> ((UserException) e).getErrorCode().getCode())
                .isEqualTo("USER400_1");

        verify(userTermsAgreementRepository, never()).save(any());
    }

    @Test
    @DisplayName("처음 동의하면 요청한 약관마다 동의 행을 저장하고 코드별 동의 시각을 돌려준다")
    void 처음_동의하면_모두_저장() {
        // given
        givenAgreed();
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(user));
        given(userTermsAgreementRepository.save(any())).willAnswer(invocation -> invocation.getArgument(0));

        // when
        TermsAgreementResponse response = userService.agreeTerms(USER_ID, new AgreeTermsRequest(ALL_CODES));

        // then
        assertThat(response.agreements())
                .extracting(TermsAgreementResponse.Item::code)
                .containsExactlyInAnyOrderElementsOf(ALL_CODES);
        verify(userTermsAgreementRepository, times(3)).save(any());
    }

    @Test
    @DisplayName("이미 동의한 약관은 다시 저장하지 않고 기존 동의 시각을 그대로 돌려준다")
    void 이미_동의한_약관은_재사용() {
        // given — SERVICE · PRIVACY는 동의되어 있고 CONTACT만 새로 동의하는 상황
        givenAgreed(service, privacy);
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(user));
        given(userTermsAgreementRepository.save(any())).willAnswer(invocation -> invocation.getArgument(0));

        // when
        TermsAgreementResponse response = userService.agreeTerms(USER_ID, new AgreeTermsRequest(ALL_CODES));

        // then
        assertThat(response.agreements()).hasSize(3);

        ArgumentCaptor<UserTermsAgreement> saved = ArgumentCaptor.forClass(UserTermsAgreement.class);
        verify(userTermsAgreementRepository, times(1)).save(saved.capture());
        assertThat(saved.getValue().getTerms()).isSameAs(contact);
    }

    @Test
    @DisplayName("같은 코드의 약관이 여러 버전 시행 중이면 최신 버전에 동의한 것으로 기록한다")
    void 최신_버전에_동의() {
        // given — SERVICE v1 · v2가 모두 시행 중이고 PRIVACY · CONTACT는 선택 약관인 상황
        Terms serviceV2 = terms(4L, TermsCode.SERVICE, 2);
        given(privacy.isRequired()).willReturn(false);
        given(contact.isRequired()).willReturn(false);
        given(termsRepository.findByEffectiveAtLessThanEqual(any()))
                .willReturn(List.of(service, serviceV2, privacy, contact));
        given(userTermsAgreementRepository.findByUserIdAndTermsIn(eq(USER_ID), anyCollection())).willReturn(List.of());
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(user));
        given(userTermsAgreementRepository.save(any())).willAnswer(invocation -> invocation.getArgument(0));

        // when
        userService.agreeTerms(USER_ID, new AgreeTermsRequest(List.of(TermsCode.SERVICE)));

        // then
        ArgumentCaptor<UserTermsAgreement> saved = ArgumentCaptor.forClass(UserTermsAgreement.class);
        verify(userTermsAgreementRepository).save(saved.capture());
        assertThat(saved.getValue().getTerms()).isSameAs(serviceV2);
    }

    @Test
    @DisplayName("프로필이 이미 있으면 USER409_1 예외가 발생한다")
    void 프로필_중복이면_예외() {
        // given
        given(teacherProfileRepository.existsById(USER_ID)).willReturn(true);
        SaveProfileRequest request = new SaveProfileRequest("한서윤", List.of(Subject.MATH), null);

        // when & then
        assertThatThrownBy(() -> userService.createProfile(USER_ID, request))
                .isInstanceOf(UserException.class)
                .extracting(e -> ((UserException) e).getErrorCode().getCode())
                .isEqualTo("USER409_1");

        verify(teacherProfileRepository, never()).save(any());
    }

    @Test
    @DisplayName("기타 과목을 골랐는데 기타 과목명이 공백이면 USER400_2 예외가 발생한다")
    void 기타_과목명_없으면_예외() {
        // given
        given(teacherProfileRepository.existsById(USER_ID)).willReturn(false);
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(user));
        SaveProfileRequest request = new SaveProfileRequest("한서윤", List.of(Subject.OTHER), "  ");

        // when & then
        assertThatThrownBy(() -> userService.createProfile(USER_ID, request))
                .isInstanceOf(UserException.class)
                .extracting(e -> ((UserException) e).getErrorCode().getCode())
                .isEqualTo("USER400_2");

        verify(teacherProfileRepository, never()).save(any());
    }

    @Test
    @DisplayName("기타 과목을 고르지 않았으면 함께 보낸 기타 과목명은 버리고 null로 저장한다")
    void 기타_과목_없으면_과목명은_null() {
        // given
        given(teacherProfileRepository.existsById(USER_ID)).willReturn(false);
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(user));
        given(teacherProfileRepository.save(any())).willAnswer(invocation -> invocation.getArgument(0));
        SaveProfileRequest request = new SaveProfileRequest("한서윤", List.of(Subject.ENGLISH), "논술");

        // when
        userService.createProfile(USER_ID, request);

        // then
        ArgumentCaptor<TeacherProfile> saved = ArgumentCaptor.forClass(TeacherProfile.class);
        verify(teacherProfileRepository).save(saved.capture());
        assertThat(saved.getValue().getSubjectOther()).isNull();
        assertThat(saved.getValue().getSubjects()).containsExactly(Subject.ENGLISH);
    }

    @Test
    @DisplayName("프로필이 없는 회원이 수정을 요청하면 USER404_2 예외가 발생한다")
    void 프로필_없으면_수정_불가() {
        // given
        given(teacherProfileRepository.findById(USER_ID)).willReturn(Optional.empty());
        SaveProfileRequest request = new SaveProfileRequest("한서윤", List.of(Subject.MATH), null);

        // when & then
        assertThatThrownBy(() -> userService.updateProfile(USER_ID, request))
                .isInstanceOf(UserException.class)
                .extracting(e -> ((UserException) e).getErrorCode().getCode())
                .isEqualTo("USER404_2");
    }

    @Test
    @DisplayName("탈퇴하면 과외 임시 저장 · 소개서(칸 먼저) · 커리큘럼(단계 · 교재 먼저, 상담 학생보다 먼저)을 지우고 캘린더 구독 주소를 폐기한다")
    void 탈퇴_삭제() {
        // given
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(user));

        // when
        userService.withdraw(USER_ID);

        // then
        InOrder inOrder = inOrder(tutoringDraftRepository, teacherIntroRepository);
        inOrder.verify(tutoringDraftRepository).deleteByTeacherId(USER_ID);
        inOrder.verify(teacherIntroRepository).deleteSectionsByTeacherId(USER_ID);
        inOrder.verify(teacherIntroRepository).deleteByTeacherId(USER_ID);
        InOrder curriculumFirst = inOrder(curriculumRepository, consultStudentRepository);
        curriculumFirst.verify(curriculumRepository).deleteStagesByTeacherId(USER_ID);
        curriculumFirst.verify(curriculumRepository).deleteTextbooksByTeacherId(USER_ID);
        curriculumFirst.verify(curriculumRepository).deleteByTeacherId(USER_ID);
        curriculumFirst.verify(consultStudentRepository).deleteByTeacherId(USER_ID);
        verify(calendarSubscriptionRepository).revokeAllByTeacherId(USER_ID);
        verify(consultStudentRepository).deleteByTeacherId(USER_ID);
    }

    @Test
    @DisplayName("탈퇴하면 작성 중이던 소개서 입력도 지운다")
    void 탈퇴_소개서_임시_저장_삭제() {
        // given
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(user));

        // when
        userService.withdraw(USER_ID);

        // then
        verify(teacherIntroInputDraftRepository).deleteByTeacherId(USER_ID);
    }

    @Test
    @DisplayName("탈퇴하면 모든 기기의 푸시 토큰을 지운다")
    void 탈퇴_푸시_토큰_삭제() {
        // given
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(user));

        // when
        userService.withdraw(USER_ID);

        // then
        verify(pushTokenRepository).deleteAllByUserId(USER_ID);
    }

    @Test
    @DisplayName("탈퇴하면 계정 파기 뒤 과외 · 수업 기록 · 학부모 · 학생 연락처 파기를 같은 트랜잭션에서 부른다")
    void 탈퇴_과외_데이터_파기() {
        // given
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(user));

        // when
        userService.withdraw(USER_ID);

        // then
        assertThat(user.isWithdrawn()).isTrue();
        verify(withdrawalDataPurger).purge(USER_ID);
    }

    @Test
    @DisplayName("탈퇴하면 카카오 회원번호를 비우기 전 값으로 탈퇴 이벤트를 발행한다 (커밋 뒤 연결 끊기용)")
    void 탈퇴_이벤트() {
        // given
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(user));

        // when
        userService.withdraw(USER_ID);

        // then
        verify(eventPublisher).publishEvent(new UserWithdrawnEvent(USER_ID, Provider.KAKAO, "kakao-1"));
        assertThat(user.getProviderId()).isNull();
    }

    @Test
    @DisplayName("탈퇴 전 확인: 입금 확인 대기 청구를 요청 순으로 학생 이름 · 남은 금액과 함께 내려주고 결제 상태를 계산한다")
    void 탈퇴_전_확인() {
        // given
        LocalDateTime base = LocalDateTime.of(2026, 12, 1, 10, 0);
        Invoice later = confirmRequested(11L, 21L, "윤서아", 160000, base.plusDays(1));
        Invoice earlier = confirmRequested(12L, 22L, "김도윤", 80000, base);
        given(invoiceRepository.findAllOfTeacherByStatusIn(USER_ID, List.of(InvoiceStatus.CONFIRM_REQUESTED)))
                .willReturn(List.of(later, earlier));
        TeacherProfile profile = TeacherProfile.create(user, "한서윤", List.of(Subject.MATH), null);
        given(teacherProfileRepository.findById(USER_ID)).willReturn(Optional.of(profile));
        given(paymentSummaryReader.summarize(profile)).willReturn(new PaymentSummary(
                new PaymentSummary.Intro(IntroState.NONE, null),
                new PaymentSummary.Passes(1, base.plusDays(30), false, List.of()),
                new PaymentSummary.Subscription(SubscriptionState.GRACE, null, true)));

        // when
        WithdrawalCheckResponse response = userService.getWithdrawalCheck(USER_ID);

        // then
        assertThat(response.pendingConfirmCount()).isEqualTo(2);
        assertThat(response.pendingConfirms())
                .extracting(WithdrawalCheckResponse.PendingConfirm::invoiceId,
                        WithdrawalCheckResponse.PendingConfirm::studentName,
                        WithdrawalCheckResponse.PendingConfirm::balance)
                .containsExactly(
                        tuple(12L, "김도윤", 80000),
                        tuple(11L, "윤서아", 160000));
        assertThat(response.hasPendingPayment()).isTrue();
        assertThat(response.hasActiveSubscription()).isTrue();
        assertThat(response.hasAvailablePass()).isTrue();
    }

    @Test
    @DisplayName("탈퇴 전 확인: 대기 청구 · 프로필이 없으면 빈 목록과 결제 상태 false")
    void 탈퇴_전_확인_빈_값() {
        // given
        given(invoiceRepository.findAllOfTeacherByStatusIn(USER_ID, List.of(InvoiceStatus.CONFIRM_REQUESTED)))
                .willReturn(List.of());
        given(teacherProfileRepository.findById(USER_ID)).willReturn(Optional.empty());

        // when
        WithdrawalCheckResponse response = userService.getWithdrawalCheck(USER_ID);

        // then
        assertThat(response.pendingConfirmCount()).isZero();
        assertThat(response.pendingConfirms()).isEmpty();
        assertThat(response.hasPendingPayment()).isFalse();
        assertThat(response.hasActiveSubscription()).isFalse();
        assertThat(response.hasAvailablePass()).isFalse();
        verify(paymentSummaryReader, never()).summarize(any());
    }

    @Test
    @DisplayName("설정 조회: 발송 기록 건수는 SENT · VIEWED 공유 수이고, 해제되지 않은 푸시 토큰이 있으면 알림 켜짐이다")
    void 설정_조회_알림_값() {
        // given
        givenSettingsProfile();
        given(linkShareRepository.countByTeacherIdAndStatusIn(USER_ID, EnumSet.of(ShareStatus.SENT, ShareStatus.VIEWED)))
                .willReturn(7L);
        given(pushTokenRepository.existsByUserIdAndRevokedAtIsNull(USER_ID)).willReturn(true);

        // when
        SettingsResponse response = userService.getSettings(USER_ID);

        // then
        assertThat(response.notification().sentCount()).isEqualTo(7);
        assertThat(response.notification().pushEnabled()).isTrue();
    }

    @Test
    @DisplayName("설정 조회: 보낸 공유와 살아 있는 푸시 토큰이 없으면 발송 기록 0건 · 알림 꺼짐이다")
    void 설정_조회_알림_기본값() {
        // given
        givenSettingsProfile();
        given(linkShareRepository.countByTeacherIdAndStatusIn(USER_ID, EnumSet.of(ShareStatus.SENT, ShareStatus.VIEWED)))
                .willReturn(0L);
        given(pushTokenRepository.existsByUserIdAndRevokedAtIsNull(USER_ID)).willReturn(false);

        // when
        SettingsResponse response = userService.getSettings(USER_ID);

        // then
        assertThat(response.notification().sentCount()).isZero();
        assertThat(response.notification().pushEnabled()).isFalse();
    }

    // 설정 조회의 프로필 · 결제 요약. 알림 값 검증에 필요한 만큼만 깐다.
    private void givenSettingsProfile() {
        TeacherProfile profile = TeacherProfile.create(user, "한서윤", List.of(Subject.MATH), null);
        given(teacherProfileRepository.findById(USER_ID)).willReturn(Optional.of(profile));
        given(paymentSummaryReader.summarize(profile)).willReturn(new PaymentSummary(
                new PaymentSummary.Intro(IntroState.NONE, null),
                new PaymentSummary.Passes(0, null, false, List.of()),
                new PaymentSummary.Subscription(SubscriptionState.NONE, null, false)));
    }

    // 청구는 정책 · 스냅샷이 있어야 만들 수 있어, 확인 API가 읽는 값만 깔아 둔 목으로 대신한다.
    private Invoice confirmRequested(long invoiceId, long tutoringId, String studentName, int balance,
                                     LocalDateTime requestedAt) {
        Tutoring tutoring = mock(Tutoring.class, withSettings().strictness(Strictness.LENIENT));
        given(tutoring.getId()).willReturn(tutoringId);
        given(tutoring.getStudentName()).willReturn(studentName);
        Invoice invoice = mock(Invoice.class, withSettings().strictness(Strictness.LENIENT));
        given(invoice.getId()).willReturn(invoiceId);
        given(invoice.getTutoring()).willReturn(tutoring);
        given(invoice.getConfirmRequestedAt()).willReturn(requestedAt);
        given(invoice.balance()).willReturn(balance);
        return invoice;
    }
}
