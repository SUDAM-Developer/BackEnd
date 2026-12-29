package com.sudam.domain.schedule.service;

import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.NotificationConsent;
import com.sudam.domain.participant.repository.ParticipantRepository;
import com.sudam.domain.payment.PaymentFixtures;
import com.sudam.domain.schedule.dto.request.TeacherEventRequest;
import com.sudam.domain.schedule.dto.response.TeacherEventResponse;
import com.sudam.domain.schedule.entity.TeacherEvent;
import com.sudam.domain.schedule.enums.EventCategory;
import com.sudam.domain.schedule.exception.ScheduleException;
import com.sudam.domain.schedule.exception.code.ScheduleErrorCode;
import com.sudam.domain.schedule.repository.TeacherEventRepository;
import com.sudam.domain.share.entity.LinkShare;
import com.sudam.domain.share.enums.ShareChannel;
import com.sudam.domain.share.enums.ShareKind;
import com.sudam.domain.share.enums.ShareSentVia;
import com.sudam.domain.share.enums.ShareSourceType;
import com.sudam.domain.share.enums.ShareStatus;
import com.sudam.domain.share.repository.LinkShareRepository;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.enums.Subject;
import com.sudam.domain.user.repository.TeacherProfileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
@DisplayName("TeacherEventService 선생님 일정 추가 · 수정 · 삭제")
class TeacherEventServiceTest {

    private static final Long TEACHER_ID = 1L;
    private static final Long SEOA_ID = 31L;
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 15, 0);
    private static final LocalDate DATE = LocalDate.of(2026, 12, 18);

    @Mock private TeacherEventRepository eventRepository;
    @Mock private TeacherProfileRepository teacherProfileRepository;
    @Mock private TutoringRepository tutoringRepository;
    @Mock private ParticipantRepository participantRepository;
    @Mock private LinkShareRepository linkShareRepository;

    private TeacherEventService service;
    private TeacherProfile teacher;
    private Tutoring seoa;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW.atZone(SEOUL).toInstant(), SEOUL);
        service = new TeacherEventService(eventRepository, teacherProfileRepository, tutoringRepository,
                participantRepository, linkShareRepository, clock);
        teacher = PaymentFixtures.teacher(TEACHER_ID, "한서윤");
        seoa = Tutoring.builder().teacher(teacher).subjects(List.of(Subject.ENGLISH)).studentName("윤서아")
                .gradeLevel(8).gradeSchoolYear(2026).build();
        ReflectionTestUtils.setField(seoa, "id", SEOA_ID);
    }

    private static TeacherEventRequest request(Long tutoringId, boolean share) {
        return new TeacherEventRequest(EventCategory.EXAM, null, tutoringId, DATE, "  기말고사 · 수학 ", share);
    }

    // 초대를 수락한 학부모
    private Participant parent() {
        Participant parent = acceptedParent();
        given(parent.getTutoring()).willReturn(seoa);
        return parent;
    }

    private static Participant acceptedParent() {
        Participant parent = mock(Participant.class);
        given(parent.getNotificationConsent()).willReturn(NotificationConsent.AGREED);
        return parent;
    }

    private void givenSaveReturnsWithId() {
        given(eventRepository.save(any(TeacherEvent.class))).willAnswer(invocation -> {
            TeacherEvent event = invocation.getArgument(0);
            ReflectionTestUtils.setField(event, "id", 70L);
            return event;
        });
    }

    @Test
    @DisplayName("'학생 없이' 일정을 추가하면 메모를 다듬어 저장하고 발송 기록은 남기지 않는다")
    void 학생_없이_추가() {
        // given
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        givenSaveReturnsWithId();

        // when
        TeacherEventResponse response = service.create(TEACHER_ID,
                new TeacherEventRequest(EventCategory.ETC, null, null, DATE, "   ", false));

        // then
        assertThat(response.eventId()).isEqualTo(70L);
        assertThat(response.categoryName()).isEqualTo("기타");
        assertThat(response.tutoringId()).isNull();
        assertThat(response.memo()).isNull();
        then(linkShareRepository).should(never()).saveAll(anyList());
    }

    @Test
    @DisplayName("'기타'에 직접 입력한 내용은 다듬어 메모와 따로 저장하고 카드 제목으로 준다")
    void 기타_직접_입력() {
        // given
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        givenSaveReturnsWithId();

        // when
        TeacherEventResponse response = service.create(TEACHER_ID,
                new TeacherEventRequest(EventCategory.ETC, " 학부모 면담 ", null, DATE, "성적표 챙기기", false));

        // then
        assertThat(response.category()).isEqualTo(EventCategory.ETC);
        assertThat(response.categoryOther()).isEqualTo("학부모 면담");
        assertThat(response.categoryName()).isEqualTo("학부모 면담");
        assertThat(response.memo()).isEqualTo("성적표 챙기기");
    }

    @Test
    @DisplayName("'기타' 내용이 공백뿐이면 쓰지 않은 것으로 보고 종류 이름은 '기타'다")
    void 기타_공백() {
        // given
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        givenSaveReturnsWithId();

        // when
        TeacherEventResponse response = service.create(TEACHER_ID,
                new TeacherEventRequest(EventCategory.ETC, "   ", null, DATE, null, false));

        // then
        assertThat(response.categoryOther()).isNull();
        assertThat(response.categoryName()).isEqualTo("기타");
    }

    @Test
    @DisplayName("종류를 '기타'에서 다른 것으로 바꾸면 함께 온 '기타' 내용도 저장하지 않는다")
    void 기타에서_다른_종류로() {
        // given
        TeacherEvent event = TeacherEvent.create(teacher, null, EventCategory.ETC, "학부모 면담", DATE, null, false);
        given(eventRepository.findById(70L)).willReturn(Optional.of(event));

        // when
        TeacherEventResponse response = service.update(TEACHER_ID, 70L,
                new TeacherEventRequest(EventCategory.CONSULT, "학부모 면담", null, DATE, null, false));

        // then
        assertThat(event.getCategoryOther()).isNull();
        assertThat(response.categoryOther()).isNull();
        assertThat(response.categoryName()).isEqualTo("상담");
    }

    @Test
    @DisplayName("공유를 켜고 추가하면 초대를 수락한 학부모마다 '일정 공유' 발송 기록(링크 화면 · 보냄 · 서버)을 남긴다")
    void 공유_추가() {
        // given
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        given(tutoringRepository.findById(SEOA_ID)).willReturn(Optional.of(seoa));
        Participant pending = mock(Participant.class);
        given(pending.getNotificationConsent()).willReturn(NotificationConsent.PENDING);
        List<Participant> parents = List.of(parent(), parent(), pending);
        given(participantRepository.findShareableParents(List.of(SEOA_ID))).willReturn(parents);
        givenSaveReturnsWithId();

        // when
        TeacherEventResponse response = service.create(TEACHER_ID, request(SEOA_ID, true));

        // then
        assertThat(response.memo()).isEqualTo("기말고사 · 수학");
        assertThat(response.studentName()).isEqualTo("윤서아");
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<LinkShare>> shares = ArgumentCaptor.forClass(List.class);
        then(linkShareRepository).should().saveAll(shares.capture());
        assertThat(shares.getValue()).hasSize(2).allSatisfy(share -> {
            assertThat(share.getKind()).isEqualTo(ShareKind.EVENT_SHARE);
            assertThat(share.getChannel()).isEqualTo(ShareChannel.LINK_PAGE);
            assertThat(share.getStatus()).isEqualTo(ShareStatus.SENT);
            assertThat(share.getSentVia()).isEqualTo(ShareSentVia.SYSTEM);
            assertThat(share.getSourceType()).isEqualTo(ShareSourceType.TEACHER_EVENT);
            assertThat(share.getSourceId()).isEqualTo(70L);
            assertThat(share.getSentAt()).isEqualTo(NOW);
        });
    }

    @Test
    @DisplayName("초대를 수락한 학부모가 없는 학생에게 공유를 켜면 SCHEDULE409_1이고 저장하지 않는다")
    void 수락_학부모_없이_공유() {
        // given
        Participant pending = mock(Participant.class);
        given(pending.getNotificationConsent()).willReturn(NotificationConsent.PENDING);
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        given(tutoringRepository.findById(SEOA_ID)).willReturn(Optional.of(seoa));
        given(participantRepository.findShareableParents(List.of(SEOA_ID))).willReturn(List.of(pending));

        // when & then
        assertThatThrownBy(() -> service.create(TEACHER_ID, request(SEOA_ID, true)))
                .isInstanceOf(ScheduleException.class)
                .extracting("errorCode").isEqualTo(ScheduleErrorCode.PARENT_LINK_REQUIRED);
        then(eventRepository).should(never()).save(any());
    }

    @Test
    @DisplayName("남의 과외나 종료한 과외는 고를 수 없다: SCHEDULE404_1")
    void 남의_과외() {
        // given
        Tutoring others = Tutoring.builder().teacher(PaymentFixtures.teacher(2L, "김하늘")).subjects(List.of(Subject.MATH))
                .studentName("박도윤").gradeLevel(8).gradeSchoolYear(2026).build();
        Tutoring ended = Tutoring.builder().teacher(teacher).subjects(List.of(Subject.MATH))
                .studentName("이준호").gradeLevel(8).gradeSchoolYear(2026).build();
        ended.end(NOW);
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        given(tutoringRepository.findById(40L)).willReturn(Optional.of(others));
        given(tutoringRepository.findById(41L)).willReturn(Optional.of(ended));

        // when & then
        assertThatThrownBy(() -> service.create(TEACHER_ID, request(40L, false)))
                .extracting("errorCode").isEqualTo(ScheduleErrorCode.TUTORING_NOT_FOUND);
        assertThatThrownBy(() -> service.create(TEACHER_ID, request(41L, false)))
                .extracting("errorCode").isEqualTo(ScheduleErrorCode.TUTORING_NOT_FOUND);
    }

    @Test
    @DisplayName("같은 학생에게 이미 공유 중인 일정을 고치면 발송 기록을 다시 남기지 않는다")
    void 공유_중_수정() {
        // given
        TeacherEvent event = TeacherEvent.create(teacher, seoa, EventCategory.EXAM, null, DATE, null, true);
        given(eventRepository.findById(70L)).willReturn(Optional.of(event));
        given(tutoringRepository.findById(SEOA_ID)).willReturn(Optional.of(seoa));
        // 기록을 다시 만들지 않으니 학부모의 과외는 읽히지 않는다.
        Participant accepted = acceptedParent();
        given(participantRepository.findShareableParents(List.of(SEOA_ID))).willReturn(List.of(accepted));

        // when
        TeacherEventResponse response = service.update(TEACHER_ID, 70L,
                new TeacherEventRequest(EventCategory.CONSULT, null, SEOA_ID, DATE.plusDays(1), null, true));

        // then
        assertThat(response.category()).isEqualTo(EventCategory.CONSULT);
        assertThat(response.date()).isEqualTo(DATE.plusDays(1));
        then(linkShareRepository).should(never()).saveAll(anyList());
    }

    @Test
    @DisplayName("공유가 새로 켜지면 발송 기록을 남긴다")
    void 공유_새로_켬() {
        // given
        TeacherEvent event = TeacherEvent.create(teacher, seoa, EventCategory.EXAM, null, DATE, null, false);
        given(eventRepository.findById(70L)).willReturn(Optional.of(event));
        given(tutoringRepository.findById(SEOA_ID)).willReturn(Optional.of(seoa));
        List<Participant> parents = List.of(parent());
        given(participantRepository.findShareableParents(List.of(SEOA_ID))).willReturn(parents);

        // when
        service.update(TEACHER_ID, 70L, request(SEOA_ID, true));

        // then
        then(linkShareRepository).should().saveAll(anyList());
    }

    @Test
    @DisplayName("남의 일정이거나 지운 일정은 SCHEDULE404_2")
    void 일정_없음() {
        // given
        TeacherEvent others = TeacherEvent.create(PaymentFixtures.teacher(2L, "김하늘"), null, EventCategory.ETC, null, DATE,
                null, false);
        TeacherEvent deleted = TeacherEvent.create(teacher, null, EventCategory.ETC, null, DATE, null, false);
        deleted.delete(NOW);
        given(eventRepository.findById(71L)).willReturn(Optional.of(others));
        given(eventRepository.findById(72L)).willReturn(Optional.of(deleted));

        // when & then
        assertThatThrownBy(() -> service.delete(TEACHER_ID, 71L))
                .extracting("errorCode").isEqualTo(ScheduleErrorCode.EVENT_NOT_FOUND);
        assertThatThrownBy(() -> service.delete(TEACHER_ID, 72L))
                .extracting("errorCode").isEqualTo(ScheduleErrorCode.EVENT_NOT_FOUND);
    }

    @Test
    @DisplayName("삭제하면 지운 시각을 남긴다")
    void 삭제() {
        // given
        TeacherEvent event = TeacherEvent.create(teacher, null, EventCategory.ETC, null, DATE, null, false);
        given(eventRepository.findById(70L)).willReturn(Optional.of(event));

        // when
        service.delete(TEACHER_ID, 70L);

        // then
        assertThat(event.getDeletedAt()).isEqualTo(NOW);
    }
}
