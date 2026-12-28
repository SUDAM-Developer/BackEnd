package com.sudam.domain.curriculum.service;

import com.sudam.domain.consult.entity.ConsultStudent;
import com.sudam.domain.consult.exception.ConsultException;
import com.sudam.domain.consult.exception.code.ConsultErrorCode;
import com.sudam.domain.consult.repository.ConsultStudentRepository;
import com.sudam.domain.curriculum.config.CurriculumProperties;
import com.sudam.domain.curriculum.entity.Curriculum;
import com.sudam.domain.curriculum.exception.CurriculumException;
import com.sudam.domain.curriculum.exception.code.CurriculumErrorCode;
import com.sudam.domain.curriculum.repository.CurriculumRepository;
import com.sudam.domain.payment.entity.CurriculumPass;
import com.sudam.domain.payment.enums.PaymentProduct;
import com.sudam.domain.payment.enums.PaymentRequestStatus;
import com.sudam.domain.payment.repository.CurriculumPassRepository;
import com.sudam.domain.payment.repository.PaymentRequestRepository;
import com.sudam.domain.tutoring.service.GradeLabel;
import com.sudam.domain.user.enums.Subject;
import com.sudam.domain.user.repository.TeacherProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 커리큘럼 생성의 DB 단계 (시작 · 끝 · 실패). 각각 짧은 트랜잭션이다.
 * AI 호출은 이 사이에 트랜잭션 밖에서 한다 — {@link CurriculumGenerationService}. 같은 클래스 안에서 부르면
 * {@code @Transactional}이 적용되지 않아서 빈을 나눴다 (소개서 생성과 같은 구조).
 */
@Service
@RequiredArgsConstructor
@Transactional
public class CurriculumGenerationStore {

    private static final List<PaymentProduct> PASS_PRODUCTS = List.of(PaymentProduct.CURRICULUM_PASS,
            PaymentProduct.BUNDLE);

    private final ConsultStudentRepository consultStudentRepository;
    private final CurriculumRepository curriculumRepository;
    private final CurriculumPassRepository curriculumPassRepository;
    private final PaymentRequestRepository paymentRequestRepository;
    private final TeacherProfileRepository teacherProfileRepository;
    private final CurriculumProperties curriculumProperties;
    private final Clock clock;

    /** 생성 시작 결과: AI 호출 · 끝내기에 필요한 값. */
    public record Started(Long curriculumId, CurriculumInput input, CurriculumPlan plan) {
    }

    /***
     * 함수 기능: 상담 학생을 잠그고, 다시 만들 수 있는지 · 이용권이 있는지 본 뒤 커리큘럼을 생성 중(PENDING)으로 둔다.
     *          처음이면 행을 새로 만든다. 이용권은 여기서 쓰지 않고 성공한 뒤 {@link #complete}에서 쓴다.
     * @throws ConsultException 상담 학생이 없거나 남의 학생 (CONSULT404_1)
     * @throws CurriculumException 과외로 만든 뒤(409_2) · 생성 중(409_1) · 이용권 없음(402_1) · 이용권 입금 확인 중(402_2)
     */
    public Started start(Long teacherId, Long consultStudentId) {
        ConsultStudent consultStudent = consultStudentRepository.findByIdForUpdate(consultStudentId)
                .filter(found -> !found.isDeleted() && found.isOwnedBy(teacherId))
                .orElseThrow(() -> new ConsultException(ConsultErrorCode.CONSULT_STUDENT_NOT_FOUND));
        LocalDateTime now = LocalDateTime.now(clock);
        CurriculumInput input = inputOf(consultStudent, now.toLocalDate());
        CurriculumPlan plan = CurriculumRule.plan(input, curriculumProperties.feePerLesson());

        // 커리큘럼 행도 잠가 고치기(PATCH)와 겹치지 않게 한다. 고치기가 먼저면 끝난 뒤 최신 행을 읽는다.
        Curriculum curriculum = curriculumRepository.findByConsultStudentIdForUpdate(consultStudentId).orElse(null);
        if (curriculum != null && curriculum.isLinkedToTutoring()) {
            throw new CurriculumException(CurriculumErrorCode.TUTORING_LINKED);
        }
        if (curriculum != null && curriculum.isGenerating(now)) {
            throw new CurriculumException(CurriculumErrorCode.GENERATING);
        }
        // 같은 학생 [다시 만들기]는 이용권을 더 쓰지 않는다 (11.5.3). 처음이면 쓸 이용권이 있어야 한다.
        if (curriculum == null || !curriculum.hasPass()) {
            ensurePassAvailable(teacherId, now);
        }

        if (curriculum == null) {
            curriculum = curriculumRepository.save(Curriculum.startFor(consultStudent.getTeacher(), consultStudent,
                    plan));
        } else {
            curriculum.startGeneration();
        }
        return new Started(curriculum.getId(), input, plan);
    }

    /***
     * 함수 기능: AI가 만든 단계 · 교재와 규칙 값을 저장하고 완료(DONE)로 둔다.
     *          처음이면 이 트랜잭션에서 이용권을 쓴다 (성공했을 때만 차감, 만료가 가까운 것부터).
     *          프로필 행을 잠가 같은 선생님의 이용권 사용을 한 줄로 세운다 (이용권 1개로 커리큘럼 2개가 생기지 않게).
     * @throws CurriculumException 그사이 이용권이 없어짐(402_1) · 커리큘럼이 없어짐(404_1). 이때 이 트랜잭션은 롤백된다
     */
    public void complete(Long teacherId, Long curriculumId, CurriculumPlan plan, CurriculumDraft draft,
                         String studentName) {
        LocalDateTime now = LocalDateTime.now(clock);
        // 잠금 순서는 과외 만들기(프로필 → 상담 학생 → 커리큘럼)와 같게 프로필 먼저다. 반대로 잡으면 서로 기다리다 멈출 수 있다.
        teacherProfileRepository.findByIdForUpdate(teacherId);
        Curriculum curriculum = curriculumRepository.findByIdForUpdate(curriculumId)
                .orElseThrow(() -> new CurriculumException(CurriculumErrorCode.CURRICULUM_NOT_FOUND));
        if (!curriculum.hasPass()) {
            CurriculumPass pass = curriculumPassRepository
                    .findFirstByTeacherIdAndUsedAtIsNullAndExpiresAtAfterOrderByExpiresAtAscIdAsc(teacherId, now)
                    .orElseThrow(() -> new CurriculumException(CurriculumErrorCode.PASS_REQUIRED));
            pass.use(now, studentName);
            curriculum.attachPass(pass);
        }
        curriculum.completeGeneration(plan, draft, now);
    }

    /***
     * 함수 기능: 실패(FAILED)로 바꾼다. 이용권은 차감하지 않고 이전 내용은 그대로 둔다.
     */
    public void fail(Long curriculumId) {
        curriculumRepository.findByIdForUpdate(curriculumId).ifPresent(Curriculum::failGeneration);
    }

    private void ensurePassAvailable(Long teacherId, LocalDateTime now) {
        if (curriculumPassRepository.existsByTeacherIdAndUsedAtIsNullAndExpiresAtAfter(teacherId, now)) {
            return;
        }
        boolean paymentPending = PASS_PRODUCTS.stream().anyMatch(product -> paymentRequestRepository
                .findByTeacherIdAndProductAndStatus(teacherId, product, PaymentRequestStatus.PENDING).isPresent());
        throw new CurriculumException(paymentPending
                ? CurriculumErrorCode.PASS_PAYMENT_PENDING
                : CurriculumErrorCode.PASS_REQUIRED);
    }

    static CurriculumInput inputOf(ConsultStudent student, LocalDate today) {
        int currentGrade = GradeLabel.currentLevel(student.getGradeLevel(), student.getGradeSchoolYear(), today);
        return new CurriculumInput(
                student.getStudentName(),
                GradeLabel.label(currentGrade, student.getGradeOther()),
                student.getSubject(),
                student.getSubject() == Subject.OTHER ? student.getSubjectOther() : student.getSubject().getName(),
                student.getCurrentLevelOther() != null ? student.getCurrentLevelOther()
                        : student.getCurrentLevel().getLabel(),
                student.getGoals().getFirst().code(),
                student.getGoals().stream()
                        .map(goal -> goal.other() != null ? goal.other() : goal.code().getLabel())
                        .collect(Collectors.joining(" · ")),
                student.getUpcomingExam(),
                student.getPeriodWeeks(),
                student.getLessonsPerWeek(),
                student.getConsultMemo());
    }
}
