package com.sudam.domain.tutoring.service;

import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.ParticipantLabel;
import com.sudam.domain.participant.repository.ParticipantRepository;
import com.sudam.domain.payment.PaymentFixtures;
import com.sudam.domain.tutoring.dto.request.TutoringSettingsUpdateRequest;
import com.sudam.domain.tutoring.dto.response.TutoringSettingsResponse;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringSetting;
import com.sudam.domain.tutoring.enums.ParentUpdateFrequency;
import com.sudam.domain.tutoring.enums.PresetType;
import com.sudam.domain.tutoring.exception.code.TutoringErrorCode;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import com.sudam.domain.tutoring.repository.TutoringSettingRepository;
import com.sudam.domain.user.enums.Subject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

@ExtendWith(MockitoExtension.class)
@DisplayName("TutoringSettingService 공유 설정 바꾸기")
class TutoringSettingServiceTest {

    private static final Long TEACHER_ID = 1L;
    private static final Long TUTORING_ID = 31L;

    @Mock private TutoringRepository tutoringRepository;
    @Mock private TutoringSettingRepository tutoringSettingRepository;
    @Mock private ParticipantRepository participantRepository;

    private TutoringSettingService service;
    private Tutoring tutoring;
    private TutoringSetting setting;

    @BeforeEach
    void setUp() {
        service = new TutoringSettingService(tutoringRepository, tutoringSettingRepository, participantRepository);
        tutoring = Tutoring.builder().teacher(PaymentFixtures.teacher(TEACHER_ID, "한서윤"))
                .subjects(List.of(Subject.ENGLISH)).studentName("윤서아").gradeLevel(10).gradeSchoolYear(2026).build();
        ReflectionTestUtils.setField(tutoring, "id", TUTORING_ID);
        setting = TutoringSetting.builder().tutoring(tutoring).presetType(PresetType.THOROUGH)
                .parentUpdateFrequency(ParentUpdateFrequency.EVERY_SESSION).homeworkNotifyEnabled(false)
                .unpaidReminderEnabled(false).build();
        given(tutoringRepository.findById(TUTORING_ID)).willReturn(Optional.of(tutoring));
    }

    @Test
    @DisplayName("보낸 키만 바꾸고 나머지와 유형은 그대로 둔다")
    void 부분_수정() {
        // given
        given(tutoringSettingRepository.findById(TUTORING_ID)).willReturn(Optional.of(setting));

        // when
        TutoringSettingsResponse response = service.update(TEACHER_ID, TUTORING_ID,
                new TutoringSettingsUpdateRequest(ParentUpdateFrequency.AT_SETTLEMENT, null, true));

        // then
        assertThat(response.parentUpdateFrequency()).isEqualTo(ParentUpdateFrequency.AT_SETTLEMENT);
        assertThat(response.homeworkNotifyEnabled()).isFalse();
        assertThat(response.unpaidReminderEnabled()).isTrue();
        assertThat(response.presetType()).isEqualTo(PresetType.THOROUGH);
    }

    @Test
    @DisplayName("학생 번호가 있으면 숙제 알림을 켤 수 있고, 없으면 TUTORING400_8")
    void 숙제_알림() {
        // given
        given(tutoringSettingRepository.findById(TUTORING_ID)).willReturn(Optional.of(setting));
        Participant parent = Participant.createParent(tutoring, ParticipantLabel.MOTHER, "010-1111-2222");
        given(participantRepository.findAllByTutoringIdAndRemovedAtIsNullOrderById(TUTORING_ID))
                .willReturn(List.of(parent));

        // when & then
        assertThatThrownBy(() -> service.update(TEACHER_ID, TUTORING_ID,
                new TutoringSettingsUpdateRequest(null, true, null)))
                .extracting("errorCode").isEqualTo(TutoringErrorCode.STUDENT_PHONE_REQUIRED);

        given(participantRepository.findAllByTutoringIdAndRemovedAtIsNullOrderById(TUTORING_ID))
                .willReturn(List.of(parent, Participant.createStudent(tutoring, "010-3333-4444")));
        assertThat(service.update(TEACHER_ID, TUTORING_ID, new TutoringSettingsUpdateRequest(null, true, null))
                .homeworkNotifyEnabled()).isTrue();
    }

    @Test
    @DisplayName("종료한 과외는 TUTORING409_2")
    void 종료() {
        // given
        tutoring.end(LocalDateTime.of(2026, 12, 1, 10, 0));

        // when & then
        assertThatThrownBy(() -> service.update(TEACHER_ID, TUTORING_ID,
                new TutoringSettingsUpdateRequest(null, null, true)))
                .extracting("errorCode").isEqualTo(TutoringErrorCode.TUTORING_ENDED);
    }
}
