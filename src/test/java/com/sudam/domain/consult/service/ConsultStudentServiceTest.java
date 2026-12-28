package com.sudam.domain.consult.service;

import com.sudam.domain.consult.dto.request.ConsultStudentRequest;
import com.sudam.domain.consult.dto.response.ConsultStudentResponse;
import com.sudam.domain.consult.dto.response.ConsultStudentSaveResponse;
import com.sudam.domain.consult.entity.ConsultStudent;
import com.sudam.domain.consult.enums.ConsultGoal;
import com.sudam.domain.consult.enums.CurrentLevel;
import com.sudam.domain.consult.enums.FrequencyChoice;
import com.sudam.domain.consult.enums.PeriodChoice;
import com.sudam.domain.consult.exception.ConsultException;
import com.sudam.domain.consult.exception.code.ConsultErrorCode;
import com.sudam.domain.consult.repository.ConsultStudentRepository;
import com.sudam.domain.curriculum.CurriculumFixtures;
import com.sudam.domain.curriculum.repository.CurriculumRepository;
import com.sudam.domain.intro.dto.IntroChoice;
import com.sudam.domain.intro.dto.request.IntroChoiceRequest;
import com.sudam.domain.payment.PaymentFixtures;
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
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
@DisplayName("ConsultStudentService 상담 학생 정보 저장 · 조회 · 수정")
class ConsultStudentServiceTest {

    private static final Long TEACHER_ID = 1L;
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    // 2026-12-14(월) 15:00 → 2026학년도
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 15, 0);

    @Mock private ConsultStudentRepository consultStudentRepository;
    @Mock private TeacherProfileRepository teacherProfileRepository;
    @Mock private CurriculumRepository curriculumRepository;
    @Mock private TutoringRepository tutoringRepository;

    private ConsultStudentService service;
    private TeacherProfile teacher;

    @BeforeEach
    void setUp() {
        service = new ConsultStudentService(consultStudentRepository, teacherProfileRepository,
                Clock.fixed(NOW.atZone(SEOUL).toInstant(), SEOUL), curriculumRepository, tutoringRepository);
        teacher = PaymentFixtures.teacher(TEACHER_ID, "한서윤");
    }

    @Test
    @DisplayName("저장하면 칩 기타 입력은 버리고, 학년도 · 주 수 · 주 n회를 계산해 남긴다")
    void 저장() {
        // given
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        given(consultStudentRepository.saveAndFlush(any(ConsultStudent.class))).willAnswer(invocation -> {
            ConsultStudent saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 12L);
            ReflectionTestUtils.setField(saved, "updatedAt", NOW);
            return saved;
        });

        // when
        ConsultStudentSaveResponse response = service.create(TEACHER_ID, request(10, null, Subject.ENGLISH, null,
                new IntroChoiceRequest<>(PeriodChoice.OTHER, " 2개월 "),
                new IntroChoiceRequest<>(FrequencyChoice.W2, "버릴 값")));

        // then
        assertThat(response).isEqualTo(new ConsultStudentSaveResponse(12L, null, false, NOW));
        ArgumentCaptor<ConsultStudent> captor = ArgumentCaptor.forClass(ConsultStudent.class);
        then(consultStudentRepository).should().saveAndFlush(captor.capture());
        ConsultStudent saved = captor.getValue();
        assertThat(saved.getTeacher()).isSameAs(teacher);
        assertThat(saved.getStudentName()).isEqualTo("이도윤");
        assertThat(saved.getGradeSchoolYear()).isEqualTo(2026);
        assertThat(saved.getGradeOther()).isNull();
        assertThat(saved.getCurrentLevelOther()).isNull();
        assertThat(saved.getPeriodLabel()).isEqualTo("2개월");
        assertThat(saved.getPeriodWeeks()).isEqualTo(8);
        assertThat(saved.getFrequencyLabel()).isEqualTo("주 2회");
        assertThat(saved.getLessonsPerWeek()).isEqualTo(2);
        assertThat(saved.getUpcomingExam()).isNull();
        assertThat(saved.getConsultMemo()).isEqualTo("실수가 많아요.");
        then(teacherProfileRepository).should(never()).findByIdForUpdate(any());
        then(consultStudentRepository).should(never())
                .findTopByTargetTutoringIdAndTutoringIsNullAndDeletedAtIsNullOrderByIdDesc(any());
    }

    @Test
    @DisplayName("이미 과외 중인 학생이면 어느 과외용인지 남기고, 조회에 targetTutoringId를 준다 (아직 연결은 아님)")
    void 기존_과외용_저장() {
        // given
        Tutoring target = CurriculumFixtures.tutoring(10L, teacher);
        given(teacherProfileRepository.findByIdForUpdate(TEACHER_ID)).willReturn(Optional.of(teacher));
        given(tutoringRepository.findById(10L)).willReturn(Optional.of(target));
        given(consultStudentRepository.saveAndFlush(any(ConsultStudent.class))).willAnswer(invocation -> {
            ConsultStudent student = invocation.getArgument(0);
            ReflectionTestUtils.setField(student, "id", 12L);
            return student;
        });

        // when
        ConsultStudentSaveResponse response = service.create(TEACHER_ID, requestFor(10L));

        // then
        ArgumentCaptor<ConsultStudent> captor = ArgumentCaptor.forClass(ConsultStudent.class);
        then(consultStudentRepository).should().saveAndFlush(captor.capture());
        ConsultStudent saved = captor.getValue();
        assertThat(saved.getTargetTutoring()).isSameAs(target);
        assertThat(response.readOnly()).isFalse();
        given(consultStudentRepository.findById(12L)).willReturn(Optional.of(saved));
        assertThat(service.get(TEACHER_ID, 12L).targetTutoringId()).isEqualTo(10L);
        assertThat(service.get(TEACHER_ID, 12L).tutoringId()).isNull();
    }

    @Test
    @DisplayName("tutoringId가 없는 · 남의 · 지운 · 종료한 과외면 404_3, 이미 커리큘럼이 연결된 과외면 409_2이고 저장하지 않는다")
    void 기존_과외용_막힘() {
        // given
        given(teacherProfileRepository.findByIdForUpdate(TEACHER_ID)).willReturn(Optional.of(teacher));
        Tutoring ended = CurriculumFixtures.tutoring(11L, teacher);
        ended.end(NOW);
        Tutoring deleted = CurriculumFixtures.tutoring(12L, teacher);
        deleted.delete(NOW);
        given(tutoringRepository.findById(9L)).willReturn(Optional.empty());
        given(tutoringRepository.findById(11L)).willReturn(Optional.of(ended));
        given(tutoringRepository.findById(12L)).willReturn(Optional.of(deleted));
        given(tutoringRepository.findById(13L)).willReturn(Optional.of(
                CurriculumFixtures.tutoring(13L, PaymentFixtures.teacher(2L, "김민준"))));
        Tutoring linkedTutoring = CurriculumFixtures.tutoring(14L, teacher);
        given(tutoringRepository.findById(14L)).willReturn(Optional.of(linkedTutoring));
        given(curriculumRepository.findByTutoringId(14L)).willReturn(Optional.of(CurriculumFixtures.generated(30L,
                teacher, CurriculumFixtures.consultStudentFor(20L, teacher, linkedTutoring), NOW)));

        // when & then
        for (long tutoringId : new long[]{9L, 11L, 12L, 13L}) {
            assertThatThrownBy(() -> service.create(TEACHER_ID, requestFor(tutoringId)))
                    .extracting("errorCode.code").isEqualTo("CONSULT404_3");
        }
        assertThatThrownBy(() -> service.create(TEACHER_ID, requestFor(14L)))
                .extracting("errorCode.code").isEqualTo("CONSULT409_2");
        then(consultStudentRepository).should(never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("같은 과외용으로 준비 중인(연결 전) 상담 학생이 있으면 409_3이고 저장하지 않는다 (이용권을 또 쓰지 않게)")
    void 기존_과외용_중복_준비_막힘() {
        // given
        Tutoring target = CurriculumFixtures.tutoring(10L, teacher);
        given(teacherProfileRepository.findByIdForUpdate(TEACHER_ID)).willReturn(Optional.of(teacher));
        given(tutoringRepository.findById(10L)).willReturn(Optional.of(target));
        given(consultStudentRepository
                .findTopByTargetTutoringIdAndTutoringIsNullAndDeletedAtIsNullOrderByIdDesc(10L))
                .willReturn(Optional.of(CurriculumFixtures.consultStudentFor(20L, teacher, target)));

        // when & then
        assertThatThrownBy(() -> service.create(TEACHER_ID, requestFor(10L)))
                .extracting("errorCode.code").isEqualTo("CONSULT409_3");
        then(consultStudentRepository).should(never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("학년 · 과목이 칩이면 기타 입력을 버린다")
    void 칩이면_기타_입력을_버린다() {
        // given
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        given(consultStudentRepository.saveAndFlush(any(ConsultStudent.class)))
                .willAnswer(invocation -> invocation.getArgument(0));

        // when
        service.create(TEACHER_ID, request(9, "버림", Subject.MATH, "버림",
                new IntroChoiceRequest<>(PeriodChoice.M3, null), new IntroChoiceRequest<>(FrequencyChoice.W2, null)));

        // then
        ArgumentCaptor<ConsultStudent> captor = ArgumentCaptor.forClass(ConsultStudent.class);
        then(consultStudentRepository).should().saveAndFlush(captor.capture());
        assertThat(captor.getValue().getGradeOther()).isNull();
        assertThat(captor.getValue().getSubjectOther()).isNull();
    }

    @Test
    @DisplayName("조회는 칩 코드 · 기타 입력 · 라벨과 계산값을 돌려준다. 학년은 학년도가 바뀐 만큼 오른다")
    void 조회() {
        // given — 2025학년도에 중3(9)으로 넣었으면 지금은 고1
        ConsultStudent saved = saved(ConsultStudent.Values.builder()
                .studentName("이도윤").gradeLevel(9).gradeSchoolYear(2025)
                .subject(Subject.OTHER).subjectOther("한국사")
                .currentLevel(CurrentLevel.OTHER).currentLevelOther("전교 50등")
                .goals(List.of(new IntroChoice<>(ConsultGoal.SCHOOL_EXAM, null), new IntroChoice<>(ConsultGoal.OTHER, "논술")))
                .upcomingExam("12월 기말고사")
                .periodLabel("2개월").periodWeeks(8).frequencyLabel("주 2회").lessonsPerWeek(2)
                .consultMemo("메모").build());
        given(consultStudentRepository.findById(12L)).willReturn(Optional.of(saved));

        // when
        ConsultStudentResponse response = service.get(TEACHER_ID, 12L);

        // then
        assertThat(response.gradeLabel()).isEqualTo("고1");
        assertThat(response.subjectName()).isEqualTo("한국사");
        assertThat(response.currentLevel()).isEqualTo(new ConsultStudentResponse.Choice("OTHER", "전교 50등", "전교 50등"));
        assertThat(response.goals()).containsExactly(new ConsultStudentResponse.Choice("SCHOOL_EXAM", null, "내신 대비"),
                new ConsultStudentResponse.Choice("OTHER", "논술", "논술"));
        assertThat(response.goal()).isEqualTo(response.goals().getFirst());
        assertThat(response.period()).isEqualTo(new ConsultStudentResponse.Choice("OTHER", "2개월", "2개월"));
        assertThat(response.frequency()).isEqualTo(new ConsultStudentResponse.Choice("W2", null, "주 2회"));
        assertThat(response.periodWeeks()).isEqualTo(8);
        assertThat(response.curriculumId()).isNull();
        assertThat(response.tutoringId()).isNull();
        assertThat(response.readOnly()).isFalse();
    }

    @Test
    @DisplayName("다른 선생님 · 지운 상담 학생은 CONSULT404_1")
    void 남의_것_404() {
        // given
        ConsultStudent others = saved(values());
        ReflectionTestUtils.setField(others, "teacher", PaymentFixtures.teacher(2L, "다른 선생님"));
        ConsultStudent deleted = saved(values());
        ReflectionTestUtils.setField(deleted, "deletedAt", NOW);
        given(consultStudentRepository.findById(12L)).willReturn(Optional.of(others));
        given(consultStudentRepository.findById(13L)).willReturn(Optional.of(deleted));

        // when & then
        assertThatThrownBy(() -> service.get(TEACHER_ID, 12L)).isInstanceOf(ConsultException.class)
                .extracting("errorCode").isEqualTo(ConsultErrorCode.CONSULT_STUDENT_NOT_FOUND);
        assertThatThrownBy(() -> service.update(TEACHER_ID, 13L, request(10, null, Subject.ENGLISH, null,
                new IntroChoiceRequest<>(PeriodChoice.M3, null), new IntroChoiceRequest<>(FrequencyChoice.W2, null))))
                .extracting("errorCode").isEqualTo(ConsultErrorCode.CONSULT_STUDENT_NOT_FOUND);
    }

    @Test
    @DisplayName("수정은 전체를 덮어쓴다")
    void 수정() {
        // given
        ConsultStudent saved = saved(values());
        given(consultStudentRepository.findById(12L)).willReturn(Optional.of(saved));

        // when
        ConsultStudentSaveResponse response = service.update(TEACHER_ID, 12L, request(11, null, Subject.MATH, null,
                new IntroChoiceRequest<>(PeriodChoice.Y1, null), new IntroChoiceRequest<>(FrequencyChoice.W3, null)));

        // then
        assertThat(response.consultStudentId()).isEqualTo(12L);
        assertThat(saved.getGradeLevel()).isEqualTo(11);
        assertThat(saved.getSubject()).isEqualTo(Subject.MATH);
        assertThat(saved.getPeriodWeeks()).isEqualTo(48);
        assertThat(saved.getLessonsPerWeek()).isEqualTo(3);
        then(consultStudentRepository).should().flush();
    }

    @Test
    @DisplayName("과외로 만든 상담 학생은 고칠 수 없다 (CONSULT409_1)")
    void 과외로_만든_뒤_409() {
        // given
        ConsultStudent saved = saved(values());
        Tutoring tutoring = Tutoring.builder().teacher(teacher).subjects(List.of(Subject.ENGLISH))
                .studentName("이도윤").gradeLevel(10).gradeSchoolYear(2026).build();
        ReflectionTestUtils.setField(saved, "tutoring", tutoring);
        given(consultStudentRepository.findById(12L)).willReturn(Optional.of(saved));

        // when & then
        assertThatThrownBy(() -> service.update(TEACHER_ID, 12L, request(11, null, Subject.MATH, null,
                new IntroChoiceRequest<>(PeriodChoice.Y1, null), new IntroChoiceRequest<>(FrequencyChoice.W3, null))))
                .extracting("errorCode").isEqualTo(ConsultErrorCode.CONSULT_STUDENT_READ_ONLY);
        assertThat(saved.getGradeLevel()).isEqualTo(10);
        then(consultStudentRepository).should(never()).flush();
    }

    // ===== 픽스처 =====

    private ConsultStudentRequest request(int gradeLevel, String gradeOther, Subject subject, String subjectOther,
                                          IntroChoiceRequest<PeriodChoice> period,
                                          IntroChoiceRequest<FrequencyChoice> frequency) {
        return new ConsultStudentRequest(" 이도윤 ", gradeLevel, gradeOther, subject, subjectOther,
                new IntroChoiceRequest<>(CurrentLevel.MIDDLE, "버림"),
                List.of(new IntroChoiceRequest<>(ConsultGoal.SCHOOL_EXAM, null)), "  ", period, frequency, " 실수가 많아요. ",
                null);
    }

    private ConsultStudentRequest requestFor(Long tutoringId) {
        return new ConsultStudentRequest("박도윤", 8, null, Subject.MATH, null,
                new IntroChoiceRequest<>(CurrentLevel.MIDDLE, null),
                List.of(new IntroChoiceRequest<>(ConsultGoal.SCHOOL_EXAM, null)), null,
                new IntroChoiceRequest<>(PeriodChoice.M3, null), new IntroChoiceRequest<>(FrequencyChoice.W2, null),
                null, tutoringId);
    }

    private ConsultStudent.Values values() {
        return ConsultStudent.Values.builder()
                .studentName("이도윤").gradeLevel(10).gradeSchoolYear(2026).subject(Subject.ENGLISH)
                .currentLevel(CurrentLevel.MIDDLE).goals(List.of(new IntroChoice<>(ConsultGoal.SCHOOL_EXAM, null)))
                .periodLabel("3개월").periodWeeks(12).frequencyLabel("주 2회").lessonsPerWeek(2).build();
    }

    private ConsultStudent saved(ConsultStudent.Values values) {
        ConsultStudent consultStudent = ConsultStudent.create(teacher, values);
        ReflectionTestUtils.setField(consultStudent, "id", 12L);
        return consultStudent;
    }
}
