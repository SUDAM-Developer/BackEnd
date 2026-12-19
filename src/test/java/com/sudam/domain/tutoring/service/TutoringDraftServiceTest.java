package com.sudam.domain.tutoring.service;

import com.sudam.domain.participant.enums.ParticipantLabel;
import com.sudam.domain.payment.dto.response.PaymentRequestResponse;
import com.sudam.domain.payment.entity.PaymentRequest;
import com.sudam.domain.payment.enums.PaymentProduct;
import com.sudam.domain.payment.enums.PaymentRequestStatus;
import com.sudam.domain.payment.enums.SubscriptionAccess;
import com.sudam.domain.payment.service.PaymentRequestResult;
import com.sudam.domain.payment.service.PaymentRequestService;
import com.sudam.domain.payment.service.SubscriptionAccessReader;
import com.sudam.domain.tutoring.dto.request.TutoringCreateRequest;
import com.sudam.domain.tutoring.dto.request.TutoringCreateRequest.Account;
import com.sudam.domain.tutoring.dto.request.TutoringCreateRequest.Invite;
import com.sudam.domain.tutoring.dto.request.TutoringCreateRequest.ParentItem;
import com.sudam.domain.tutoring.dto.request.TutoringCreateRequest.Policy;
import com.sudam.domain.tutoring.dto.request.TutoringCreateRequest.Preset;
import com.sudam.domain.tutoring.dto.request.TutoringCreateRequest.ScheduleItem;
import com.sudam.domain.tutoring.dto.request.TutoringCreateRequest.Settings;
import com.sudam.domain.tutoring.dto.request.TutoringCreateRequest.Student;
import com.sudam.domain.tutoring.dto.request.TutoringCreateRequest.TextbookItem;
import com.sudam.domain.tutoring.dto.response.TutoringDraftResponse;
import com.sudam.domain.tutoring.dto.response.TutoringDraftSaveResponse;
import com.sudam.domain.tutoring.entity.TutoringDraft;
import com.sudam.domain.tutoring.enums.ParentUpdateFrequency;
import com.sudam.domain.tutoring.enums.PaymentTiming;
import com.sudam.domain.tutoring.enums.ProgressUnit;
import com.sudam.domain.tutoring.enums.TutoringDraftCardStatus;
import com.sudam.domain.tutoring.enums.TutoringDraftStatus;
import com.sudam.domain.tutoring.enums.TutoringStatus;
import com.sudam.domain.tutoring.exception.TutoringException;
import com.sudam.domain.tutoring.repository.TutoringDraftRepository;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.entity.User;
import com.sudam.domain.user.enums.Provider;
import com.sudam.domain.user.enums.Subject;
import com.sudam.domain.user.repository.TeacherProfileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
@DisplayName("TutoringDraftService 과외 임시 저장 · 카드")
class TutoringDraftServiceTest {

    private static final Long TEACHER_ID = 1L;
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 14, 10);

    @Mock
    private TutoringDraftRepository draftRepository;
    @Mock
    private TutoringRepository tutoringRepository;
    @Mock
    private TeacherProfileRepository teacherProfileRepository;
    @Mock
    private TutoringCreateService tutoringCreateService;
    @Mock
    private SubscriptionAccessReader subscriptionAccessReader;
    @Mock
    private PaymentRequestService paymentRequestService;

    private TutoringDraftService service;
    private TeacherProfile teacher;

    @BeforeEach
    void setUp() {
        service = new TutoringDraftService(draftRepository, tutoringRepository, teacherProfileRepository,
                tutoringCreateService, subscriptionAccessReader, paymentRequestService);
        teacher = TeacherProfile.create(User.createTeacher(Provider.KAKAO, "kakao-1", "t@sudam.app"), "한서윤",
                List.of(Subject.MATH), null);
        ReflectionTestUtils.setField(teacher, "id", TEACHER_ID);
    }

    private static TutoringCreateRequest request(String studentName, Long draftId) {
        return new TutoringCreateRequest(
                new Preset(false, ParentUpdateFrequency.EVERY_SESSION),
                new Student(studentName, 8, null, List.of(Subject.MATH), null),
                List.of(new TextbookItem("쎈 중2-1", ProgressUnit.SECTION, null, 1)),
                List.of(new ScheduleItem(2, LocalTime.of(17, 0), LocalTime.of(18, 30))),
                new Policy(8, PaymentTiming.PREPAID, 360000),
                new Account(null, "국민은행", "123456-01-401492", "한서윤"),
                new Settings(ParentUpdateFrequency.EVERY_SESSION, true, false),
                new Invite(List.of(new ParentItem("010-2468-0525", ParticipantLabel.MOTHER)), null),
                draftId, null, null);
    }

    private void givenSubscriptionNeeded(SubscriptionAccess access, long activeCount) {
        given(teacherProfileRepository.findByIdForUpdate(TEACHER_ID)).willReturn(Optional.of(teacher));
        given(subscriptionAccessReader.check(TEACHER_ID)).willReturn(access);
        given(tutoringRepository.countByTeacherIdAndStatusAndDeletedAtIsNull(TEACHER_ID, TutoringStatus.ACTIVE))
                .willReturn(activeCount);
    }

    private static PaymentRequestResult pendingResult() {
        return new PaymentRequestResult(new PaymentRequestResponse(60L, PaymentProduct.SUBSCRIPTION, "구독", 4900,
                "한서윤", PaymentRequestStatus.PENDING, NOW, null, null), true);
    }

    @Test
    @DisplayName("구독이 필요하면 저장본을 새로 만들고 그 ID를 연결한 구독 결제 요청을 만든다")
    void 새로_저장() {
        // given
        givenSubscriptionNeeded(SubscriptionAccess.REQUIRED, 1);
        given(draftRepository.findByTeacherIdAndStatus(TEACHER_ID, TutoringDraftStatus.SAVED))
                .willReturn(Optional.empty());
        given(draftRepository.save(any(TutoringDraft.class))).willAnswer(inv -> {
            TutoringDraft saved = inv.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 7L);
            return saved;
        });
        given(paymentRequestService.request(TEACHER_ID, PaymentProduct.SUBSCRIPTION, 7L)).willReturn(pendingResult());

        // when
        TutoringDraftSaveResponse response = service.save(TEACHER_ID, request("박도윤", null));

        // then
        assertThat(response.draftId()).isEqualTo(7L);
        assertThat(response.studentName()).isEqualTo("박도윤");
        assertThat(response.paymentRequest().paymentRequestId()).isEqualTo(60L);
    }

    @Test
    @DisplayName("저장본이 이미 있으면 새로 만들지 않고 입력값을 덮어쓴다 (반려 뒤 다시 저장)")
    void 덮어쓰기() {
        // given
        givenSubscriptionNeeded(SubscriptionAccess.REQUIRED, 1);
        TutoringDraft existing = TutoringDraft.save(teacher, request("박도윤", null));
        ReflectionTestUtils.setField(existing, "id", 7L);
        given(draftRepository.findByTeacherIdAndStatus(TEACHER_ID, TutoringDraftStatus.SAVED))
                .willReturn(Optional.of(existing));
        given(paymentRequestService.request(TEACHER_ID, PaymentProduct.SUBSCRIPTION, 7L)).willReturn(pendingResult());

        // when
        TutoringDraftSaveResponse response = service.save(TEACHER_ID, request("김서아", null));

        // then
        assertThat(response.draftId()).isEqualTo(7L);
        assertThat(existing.getStudentName()).isEqualTo("김서아");
        assertThat(existing.getPayload().student().name()).isEqualTo("김서아");
        then(draftRepository).should(never()).save(any());
    }

    @Test
    @DisplayName("구독 결제가 승인 대기면 TUTORING402_2이고 저장하지 않는다")
    void 승인_대기() {
        // given
        given(teacherProfileRepository.findByIdForUpdate(TEACHER_ID)).willReturn(Optional.of(teacher));
        given(subscriptionAccessReader.check(TEACHER_ID)).willReturn(SubscriptionAccess.PENDING);

        // when & then
        assertThatThrownBy(() -> service.save(TEACHER_ID, request("박도윤", null)))
                .isInstanceOf(TutoringException.class)
                .extracting(e -> ((TutoringException) e).getErrorCode().getCode())
                .isEqualTo("TUTORING402_2");
        then(draftRepository).should(never()).save(any());
        then(paymentRequestService).should(never()).request(anyLong(), any(), any());
    }

    @Test
    @DisplayName("수업 중 과외가 없거나 구독이 이용 중이면 TUTORING409_1이다")
    void 구독_필요_없음() {
        // given
        givenSubscriptionNeeded(SubscriptionAccess.USABLE, 1);

        // when & then
        assertThatThrownBy(() -> service.save(TEACHER_ID, request("박도윤", null)))
                .isInstanceOf(TutoringException.class)
                .extracting(e -> ((TutoringException) e).getErrorCode().getCode())
                .isEqualTo("TUTORING409_1");

        givenSubscriptionNeeded(SubscriptionAccess.REQUIRED, 0);
        assertThatThrownBy(() -> service.save(TEACHER_ID, request("박도윤", null)))
                .isInstanceOf(TutoringException.class)
                .extracting(e -> ((TutoringException) e).getErrorCode().getCode())
                .isEqualTo("TUTORING409_1");
    }

    @Test
    @DisplayName("저장 본문에 draftId가 있으면 TUTORING400_4이다")
    void 저장본_안의_draftId() {
        // when & then
        assertThatThrownBy(() -> service.save(TEACHER_ID, request("박도윤", 3L)))
                .isInstanceOf(TutoringException.class)
                .extracting(e -> ((TutoringException) e).getErrorCode().getCode())
                .isEqualTo("TUTORING400_4");
    }

    @Test
    @DisplayName("카드 상태: 이용 중이면 APPROVED, 승인 대기면 PENDING, 최근 요청 반려면 REJECTED, 그 외 PAYMENT_REQUIRED")
    void 카드_상태() {
        // given
        TutoringDraft draft = TutoringDraft.save(teacher, request("박도윤", null));
        ReflectionTestUtils.setField(draft, "id", 7L);
        given(draftRepository.findByTeacherIdAndStatus(TEACHER_ID, TutoringDraftStatus.SAVED))
                .willReturn(Optional.of(draft));
        PaymentRequest rejected = PaymentRequest.request(teacher, PaymentProduct.SUBSCRIPTION, 4900, "한서윤", NOW);
        ReflectionTestUtils.setField(rejected, "id", 61L);
        ReflectionTestUtils.setField(rejected, "status", PaymentRequestStatus.REJECTED);
        given(subscriptionAccessReader.latestSubscriptionRequest(TEACHER_ID)).willReturn(Optional.of(rejected));

        // when & then
        given(subscriptionAccessReader.check(TEACHER_ID)).willReturn(SubscriptionAccess.USABLE);
        TutoringDraftResponse approved = service.current(TEACHER_ID);
        assertThat(approved.status()).isEqualTo(TutoringDraftCardStatus.APPROVED);
        assertThat(approved.draftId()).isEqualTo(7L);
        assertThat(approved.paymentRequestId()).isEqualTo(61L);
        assertThat(approved.payload().student().name()).isEqualTo("박도윤");

        given(subscriptionAccessReader.check(TEACHER_ID)).willReturn(SubscriptionAccess.PENDING);
        assertThat(service.current(TEACHER_ID).status()).isEqualTo(TutoringDraftCardStatus.PENDING);

        given(subscriptionAccessReader.check(TEACHER_ID)).willReturn(SubscriptionAccess.REQUIRED);
        assertThat(service.current(TEACHER_ID).status()).isEqualTo(TutoringDraftCardStatus.REJECTED);

        ReflectionTestUtils.setField(rejected, "status", PaymentRequestStatus.APPROVED);
        assertThat(service.current(TEACHER_ID).status()).isEqualTo(TutoringDraftCardStatus.PAYMENT_REQUIRED);
    }

    @Test
    @DisplayName("저장본이 없으면 카드는 null이다")
    void 저장본_없음() {
        // given
        given(draftRepository.findByTeacherIdAndStatus(TEACHER_ID, TutoringDraftStatus.SAVED))
                .willReturn(Optional.empty());

        // when & then
        assertThat(service.current(TEACHER_ID)).isNull();
    }

    @Test
    @DisplayName("내 저장본을 지우면 행을 지운다 (구독 결제 요청은 건드리지 않는다)")
    void 저장본_삭제() {
        // given
        TutoringDraft draft = TutoringDraft.save(teacher, request("박도윤", null));
        ReflectionTestUtils.setField(draft, "id", 7L);
        given(draftRepository.findById(7L)).willReturn(Optional.of(draft));

        // when
        service.delete(TEACHER_ID, 7L);

        // then
        then(draftRepository).should().delete(draft);
        then(paymentRequestService).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("남의 저장본이면 지우지 않고 TUTORING404_3이다")
    void 남의_저장본_삭제() {
        // given
        TeacherProfile other = TeacherProfile.create(User.createTeacher(Provider.KAKAO, "kakao-2", "o@sudam.app"),
                "김선생", List.of(Subject.MATH), null);
        ReflectionTestUtils.setField(other, "id", 2L);
        TutoringDraft draft = TutoringDraft.save(other, request("박도윤", null));
        given(draftRepository.findById(7L)).willReturn(Optional.of(draft));

        // when & then
        assertThatThrownBy(() -> service.delete(TEACHER_ID, 7L))
                .isInstanceOf(TutoringException.class)
                .extracting(e -> ((TutoringException) e).getErrorCode().getCode())
                .isEqualTo("TUTORING404_3");
        then(draftRepository).should(never()).delete(any());
    }

    @Test
    @DisplayName("이미 과외를 만든(사용한) 저장본이면 TUTORING404_3이다")
    void 사용한_저장본_삭제() {
        // given
        TutoringDraft draft = TutoringDraft.save(teacher, request("박도윤", null));
        draft.markUsed(null, NOW);
        given(draftRepository.findById(7L)).willReturn(Optional.of(draft));

        // when & then
        assertThatThrownBy(() -> service.delete(TEACHER_ID, 7L))
                .isInstanceOf(TutoringException.class)
                .extracting(e -> ((TutoringException) e).getErrorCode().getCode())
                .isEqualTo("TUTORING404_3");
        then(draftRepository).should(never()).delete(any());
    }

    @Test
    @DisplayName("없는 저장본이면 TUTORING404_3이다")
    void 없는_저장본_삭제() {
        // given
        given(draftRepository.findById(7L)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> service.delete(TEACHER_ID, 7L))
                .isInstanceOf(TutoringException.class)
                .extracting(e -> ((TutoringException) e).getErrorCode().getCode())
                .isEqualTo("TUTORING404_3");
    }
}
