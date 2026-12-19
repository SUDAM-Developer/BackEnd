package com.sudam.domain.tutoring.repository;

import com.sudam.domain.participant.enums.ParticipantLabel;
import com.sudam.domain.payment.entity.PaymentRequest;
import com.sudam.domain.payment.enums.PaymentProduct;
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
import com.sudam.domain.tutoring.entity.TutoringDraft;
import com.sudam.domain.tutoring.enums.ParentUpdateFrequency;
import com.sudam.domain.tutoring.enums.PaymentTiming;
import com.sudam.domain.tutoring.enums.ProgressUnit;
import com.sudam.domain.tutoring.enums.TutoringDraftStatus;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.entity.User;
import com.sudam.domain.user.enums.Provider;
import com.sudam.domain.user.enums.Subject;
import com.sudam.global.config.JpaConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 과외 임시 저장을 실제 MySQL로 확인한다: JSON 본문 왕복, '저장본은 선생님당 1건' 유일 제약(saved_key), 탈퇴 삭제.
 * 각 테스트는 롤백되어 데이터를 남기지 않는다.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(JpaConfig.class)
@DisplayName("TutoringDraftRepository 임시 저장 (MySQL)")
class TutoringDraftRepositoryTest {

    @Autowired private TestEntityManager em;
    @Autowired private TutoringDraftRepository repository;

    private TeacherProfile teacher;

    @BeforeEach
    void setUp() {
        User user = em.persist(User.createTeacher(Provider.KAKAO, "tutoring-draft-it", "tutoring-draft@sudam.app"));
        teacher = em.persist(TeacherProfile.create(user, "한서윤", List.of(Subject.MATH), null));
        em.flush();
    }

    private static TutoringCreateRequest request(String studentName) {
        return new TutoringCreateRequest(
                new Preset(false, ParentUpdateFrequency.EVERY_SESSION),
                new Student(studentName, 8, null, List.of(Subject.MATH, Subject.ENGLISH), null),
                List.of(new TextbookItem("쎈 중2-1", ProgressUnit.SECTION, null, 1)),
                List.of(new ScheduleItem(2, LocalTime.of(17, 0), LocalTime.of(18, 30))),
                new Policy(8, PaymentTiming.PREPAID, 360000),
                new Account("004", "국민은행", "123456-01-401492", "한서윤"),
                new Settings(ParentUpdateFrequency.EVERY_SESSION, true, false),
                new Invite(List.of(new ParentItem("010-2468-0525", ParticipantLabel.MOTHER)), "010-5555-0192"),
                null, null, null);
    }

    @Test
    @DisplayName("저장한 과외 입력값은 JSON으로 저장됐다가 같은 값으로 읽힌다")
    void JSON_왕복() {
        // given
        TutoringCreateRequest original = request("박도윤");
        Long id = repository.saveAndFlush(TutoringDraft.save(teacher, original)).getId();
        em.clear();

        // when
        TutoringDraft found = repository.findByTeacherIdAndStatus(teacher.getId(), TutoringDraftStatus.SAVED)
                .orElseThrow();

        // then
        assertThat(found.getId()).isEqualTo(id);
        assertThat(found.getStudentName()).isEqualTo("박도윤");
        assertThat(found.getPayload()).isEqualTo(original);
    }

    @Test
    @DisplayName("같은 선생님의 두 번째 SAVED 저장본은 DB 유일 제약(saved_key)으로 막힌다")
    void 저장본_1건() {
        // given
        repository.saveAndFlush(TutoringDraft.save(teacher, request("박도윤")));

        // when & then
        assertThatThrownBy(() -> repository.saveAndFlush(TutoringDraft.save(teacher, request("김서아"))))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("탈퇴 정리는 선생님의 저장본을 모두 지운다")
    void 탈퇴_삭제() {
        // given
        repository.saveAndFlush(TutoringDraft.save(teacher, request("박도윤")));

        // when
        int deleted = repository.deleteByTeacherId(teacher.getId());

        // then
        assertThat(deleted).isEqualTo(1);
        assertThat(repository.findByTeacherIdAndStatus(teacher.getId(), TutoringDraftStatus.SAVED)).isEmpty();
    }

    @Test
    @DisplayName("저장본을 지우면 구독 결제 요청은 남고 저장본 연결(tutoring_draft_id)만 NULL이 된다")
    void 저장본_삭제_결제_요청_유지() {
        // given
        TutoringDraft draft = repository.saveAndFlush(TutoringDraft.save(teacher, request("박도윤")));
        PaymentRequest paymentRequest = PaymentRequest.request(teacher, PaymentProduct.SUBSCRIPTION, 4900, "한서윤",
                LocalDateTime.of(2026, 12, 19, 10, 0));
        paymentRequest.linkTutoringDraft(draft.getId());
        Long paymentRequestId = em.persistAndFlush(paymentRequest).getId();

        // when
        repository.delete(draft);
        em.flush();
        em.clear();

        // then
        assertThat(repository.findById(draft.getId())).isEmpty();
        PaymentRequest kept = em.find(PaymentRequest.class, paymentRequestId);
        assertThat(kept).isNotNull();
        assertThat(kept.getTutoringDraftId()).isNull();
    }
}
