package com.sudam.domain.makeup.repository;

import com.sudam.domain.makeup.entity.MakeupCandidate;
import com.sudam.domain.makeup.entity.MakeupRequest;
import com.sudam.domain.makeup.enums.MakeupRequestStatus;
import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.ParticipantLabel;
import com.sudam.domain.participant.repository.ParticipantRepository;
import com.sudam.domain.session.entity.Session;
import com.sudam.domain.session.enums.CancelReason;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.entity.User;
import com.sudam.domain.user.enums.Provider;
import com.sudam.domain.user.enums.Subject;
import com.sudam.global.config.JpaConfig;
import org.hibernate.Hibernate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 학생 상세가 쓰는 과외별 조회와 홈 '보강 답변 확인'이 쓰는 선생님별 조회를 실제 MySQL로 확인한다. 과외 범위(다른 과외 행이 섞이지 않음)는 권한 경계라
 * Mock으로는 확인할 수 없다. 각 테스트는 롤백되어 데이터를 남기지 않는다.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(JpaConfig.class)
@DisplayName("학생 상세 조회 — 보강 요청 · 참여자 과외 범위 (MySQL)")
class MakeupRequestRepositoryIntegrationTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 15, 0);
    private static final Set<MakeupRequestStatus> OPEN = Set.of(MakeupRequestStatus.SENT,
            MakeupRequestStatus.OTHER_DATE_REQUESTED, MakeupRequestStatus.SELECTED);

    @Autowired private TestEntityManager em;
    @Autowired private MakeupRequestRepository makeupRequestRepository;
    @Autowired private ParticipantRepository participantRepository;

    private TeacherProfile teacher;
    private Tutoring tutoringA;
    private Tutoring tutoringB;
    private Participant parentA;

    @BeforeEach
    void setUp() {
        User user = em.persist(User.createTeacher(Provider.KAKAO, "detail-it", "detail-it@sudam.app"));
        teacher = em.persist(TeacherProfile.create(user, "한서윤", List.of(Subject.MATH), null));
        tutoringA = em.persist(tutoring(teacher, "윤서아"));
        tutoringB = em.persist(tutoring(teacher, "김하린"));
        parentA = em.persist(Participant.createParent(tutoringA, ParticipantLabel.MOTHER, "01000000002"));
    }

    @Test
    @DisplayName("그 과외의 이 상태들 보강 요청만 최신 순으로 주고, 확정 요청은 보강 회차를 함께 읽는다")
    void 과외별_진행_중_보강_요청() {
        // given — A: SENT · SELECTED · OTHER_DATE_REQUESTED, B: SENT
        MakeupRequest sentA = em.persist(send(tutoringA, 1));
        MakeupRequest selectedA = send(tutoringA, 2);
        Session makeupSession = em.persist(
                Session.scheduleMakeup(tutoringA, NOW.toLocalDate().plusDays(3), LocalTime.of(20, 0),
                        LocalTime.of(21, 30)));
        selectedA.select(parentA, makeupSession, NOW.minusHours(1));
        em.persist(selectedA);
        MakeupRequest otherDateA = send(tutoringA, 3);
        otherDateA.requestOtherDate(NOW.minusHours(2));
        em.persist(otherDateA);
        em.persist(send(tutoringB, 4));
        em.flush();
        em.clear();

        // when
        List<MakeupRequest> found = makeupRequestRepository.findOpenByTutoringId(tutoringA.getId(), OPEN);
        List<MakeupRequest> sentOnly = makeupRequestRepository.findOpenByTutoringId(tutoringA.getId(),
                Set.of(MakeupRequestStatus.SENT));

        // then
        assertThat(found).extracting(MakeupRequest::getId)
                .containsExactly(otherDateA.getId(), selectedA.getId(), sentA.getId());
        MakeupRequest loadedSelected = found.get(1);
        assertThat(Hibernate.isInitialized(loadedSelected.getMakeupSession())).isTrue();
        assertThat(loadedSelected.getMakeupSession().getSessionDate()).isEqualTo(NOW.toLocalDate().plusDays(3));
        assertThat(sentOnly).extracting(MakeupRequest::getId).containsExactly(sentA.getId());
    }

    @Test
    @DisplayName("선생님의 선택 대기 · 다른 날짜 요청만 주고, 확정 · 삭제된 과외 · 다른 선생님의 요청은 뺀다")
    void 선생님의_진행_중_보강_요청() {
        // given — A: SENT · OTHER_DATE_REQUESTED · SELECTED, B(삭제): SENT, 다른 선생님: SENT
        MakeupRequest sentA = em.persist(send(tutoringA, 1));
        MakeupRequest otherDateA = send(tutoringA, 2);
        otherDateA.requestOtherDate(NOW.minusHours(2));
        em.persist(otherDateA);
        MakeupRequest selectedA = send(tutoringA, 3);
        Session makeupSession = em.persist(
                Session.scheduleMakeup(tutoringA, NOW.toLocalDate().plusDays(3), LocalTime.of(20, 0),
                        LocalTime.of(21, 30)));
        selectedA.select(parentA, makeupSession, NOW.minusHours(1));
        em.persist(selectedA);
        em.persist(send(tutoringB, 4));
        tutoringB.delete(NOW);
        User otherUser = em.persist(User.createTeacher(Provider.KAKAO, "detail-it-2", "detail-it-2@sudam.app"));
        TeacherProfile otherTeacher = em.persist(TeacherProfile.create(otherUser, "박지후", List.of(Subject.MATH), null));
        em.persist(send(em.persist(tutoring(otherTeacher, "이도윤")), 5));
        em.flush();
        em.clear();

        // when
        List<MakeupRequest> found = makeupRequestRepository.findOpenOfTeacher(teacher.getId());

        // then
        assertThat(found).extracting(MakeupRequest::getId)
                .containsExactlyInAnyOrder(sentA.getId(), otherDateA.getId());
        assertThat(found).allSatisfy(request ->
                assertThat(Hibernate.isInitialized(request.getCanceledSession())).isTrue());
    }

    @Test
    @DisplayName("과외의 참여자는 삭제된 사람을 빼고 등록 순으로, 다른 과외 참여자 없이 준다")
    void 과외별_참여자() {
        // given
        Participant student = em.persist(Participant.createStudent(tutoringA, "01000000003"));
        Participant removed = em.persist(Participant.createParent(tutoringA, ParticipantLabel.FATHER, "01000000004"));
        removed.remove(NOW);
        em.persist(Participant.createParent(tutoringB, ParticipantLabel.MOTHER, "01000000005"));
        em.flush();
        em.clear();

        // when
        List<Participant> found = participantRepository.findAllByTutoringIdAndRemovedAtIsNullOrderById(
                tutoringA.getId());

        // then
        assertThat(found).extracting(Participant::getId).containsExactly(parentA.getId(), student.getId());
    }

    private static Tutoring tutoring(TeacherProfile teacher, String studentName) {
        return Tutoring.builder().teacher(teacher).subjects(List.of(Subject.MATH))
                .studentName(studentName).gradeLevel(8).gradeSchoolYear(2026).build();
    }

    // 휴강 회차를 저장하고 그 휴강의 보강 요청(SENT)을 만든다. 휴강 날짜는 과외마다 다르게 준다.
    private MakeupRequest send(Tutoring tutoring, int daysAgo) {
        LocalDate canceledDate = NOW.toLocalDate().minusDays(daysAgo);
        Session canceled = em.persist(Session.cancelRegular(tutoring, null, null, canceledDate,
                CancelReason.TEACHER, false, NOW.minusDays(daysAgo + 1)));
        return MakeupRequest.send(canceled, List.of(new MakeupCandidate(NOW.toLocalDate().plusDays(3),
                LocalTime.of(20, 0), LocalTime.of(21, 30))), NOW.minusDays(daysAgo));
    }
}
