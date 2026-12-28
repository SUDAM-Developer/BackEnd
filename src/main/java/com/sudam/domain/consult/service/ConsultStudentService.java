package com.sudam.domain.consult.service;

import com.sudam.domain.consult.dto.request.ConsultStudentRequest;
import com.sudam.domain.consult.dto.response.ConsultStudentResponse;
import com.sudam.domain.consult.dto.response.ConsultStudentSaveResponse;
import com.sudam.domain.consult.entity.ConsultStudent;
import com.sudam.domain.consult.enums.FrequencyChoice;
import com.sudam.domain.consult.enums.PeriodChoice;
import com.sudam.domain.consult.exception.ConsultException;
import com.sudam.domain.consult.exception.code.ConsultErrorCode;
import com.sudam.domain.consult.repository.ConsultStudentRepository;
import com.sudam.domain.curriculum.entity.Curriculum;
import com.sudam.domain.curriculum.repository.CurriculumRepository;
import com.sudam.domain.intro.dto.IntroChoice;
import com.sudam.domain.intro.dto.request.IntroChoiceRequest;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.enums.TutoringStatus;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import com.sudam.domain.tutoring.service.GradeLabel;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.enums.Subject;
import com.sudam.domain.user.repository.TeacherProfileRepository;
import com.sudam.global.util.SchoolYear;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/**
 * 첫 과외 준비 ② '학생 정보 넣기' (11.3.1 T-26). [커리큘럼 초안 받기]는 이 저장(이미 있으면 수정) 뒤에 커리큘럼 초안을 부른다.
 * 커리큘럼 생성 · 이용권은 curriculum 도메인이 맡는다. 응답의 curriculumId는 한 번이라도 생성에 성공한 커리큘럼이다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ConsultStudentService {

    private static final int OTHER_GRADE = 0;

    private final ConsultStudentRepository consultStudentRepository;
    private final TeacherProfileRepository teacherProfileRepository;
    private final Clock clock;
    private final CurriculumRepository curriculumRepository;
    private final TutoringRepository tutoringRepository;

    /***
     * 함수 기능: 상담 학생 정보를 새로 저장한다.
     * @param teacherId 로그인한 선생님
     * @param request 학생 정보 (필수 7개는 검증을 마친 값)
     * @return 상담 학생 ID · 커리큘럼 ID(없음) · 읽기 전용 여부 · 저장 시각
     * @throws ConsultException 선생님 프로필 없음(404_2) · tutoringId가 내 수업 중 과외가 아님(404_3) ·
     *                          그 과외에 이미 커리큘럼이 있음(409_2) · 그 과외용으로 준비 중인 상담 학생이 있음(409_3)
     */
    @Transactional
    public ConsultStudentSaveResponse create(Long teacherId, ConsultStudentRequest request) {
        // 기존 과외용이면 프로필을 먼저 잠가, 화면 두 개에서 동시에 저장해도 하나만 통과하게 한다 (findTarget의 중복 확인).
        TeacherProfile teacher = (request.tutoringId() == null
                ? teacherProfileRepository.findById(teacherId)
                : teacherProfileRepository.findByIdForUpdate(teacherId))
                .orElseThrow(() -> new ConsultException(ConsultErrorCode.TEACHER_PROFILE_NOT_FOUND));
        ConsultStudent consultStudent = request.tutoringId() == null
                ? ConsultStudent.create(teacher, values(request))
                : ConsultStudent.createFor(teacher, values(request), findTarget(teacherId, request.tutoringId()));
        ConsultStudent saved = consultStudentRepository.saveAndFlush(consultStudent);
        log.info("[상담 학생 등록] consultStudentId={}", saved.getId());
        return toSaveResponse(saved);
    }

    /***
     * 함수 기능: 상담 학생 정보를 조회한다 (T-26 다시 열기).
     * @throws ConsultException 없거나 지웠거나 내 상담 학생이 아님(404_1)
     */
    public ConsultStudentResponse get(Long teacherId, Long consultStudentId) {
        ConsultStudent consultStudent = findOwned(teacherId, consultStudentId);
        LocalDate today = LocalDate.now(clock);
        int currentGrade = GradeLabel.currentLevel(consultStudent.getGradeLevel(),
                consultStudent.getGradeSchoolYear(), today);
        PeriodChoice period = PeriodChoice.fromLabel(consultStudent.getPeriodLabel());
        FrequencyChoice frequency = FrequencyChoice.fromLabel(consultStudent.getFrequencyLabel());
        List<ConsultStudentResponse.Choice> goals = consultStudent.getGoals().stream()
                .map(goal -> choice(goal.code().name(), goal.other(), goal.code().getLabel()))
                .toList();

        return new ConsultStudentResponse(
                consultStudent.getId(),
                consultStudent.getStudentName(),
                consultStudent.getGradeLevel(),
                consultStudent.getGradeOther(),
                GradeLabel.label(currentGrade, consultStudent.getGradeOther()),
                consultStudent.getSubject(),
                consultStudent.getSubjectOther(),
                consultStudent.getSubject() == Subject.OTHER
                        ? consultStudent.getSubjectOther() : consultStudent.getSubject().getName(),
                choice(consultStudent.getCurrentLevel().name(), consultStudent.getCurrentLevelOther(),
                        consultStudent.getCurrentLevel().getLabel()),
                goals,
                goals.getFirst(),
                consultStudent.getUpcomingExam(),
                labelChoice(period.name(), period == PeriodChoice.OTHER, consultStudent.getPeriodLabel()),
                labelChoice(frequency.name(), frequency == FrequencyChoice.OTHER, consultStudent.getFrequencyLabel()),
                consultStudent.getPeriodWeeks(),
                consultStudent.getLessonsPerWeek(),
                consultStudent.getConsultMemo(),
                curriculumIdOf(consultStudent.getId()),
                consultStudent.getTutoring() == null ? null : consultStudent.getTutoring().getId(),
                consultStudent.activeTargetTutoringId(),
                consultStudent.isReadOnly(),
                consultStudent.getCreatedAt(),
                consultStudent.getUpdatedAt());
    }

    /***
     * 함수 기능: 상담 학생 정보를 덮어쓴다. 이미 받은 커리큘럼은 바뀌지 않는다 ([다시 만들기]로 반영).
     *          어느 과외용인지(tutoringId)는 저장할 때 정해지고 여기서 바꾸지 않는다.
     * @throws ConsultException 없거나 내 상담 학생이 아님(404_1), 과외로 만든 뒤(409_1)
     */
    @Transactional
    public ConsultStudentSaveResponse update(Long teacherId, Long consultStudentId, ConsultStudentRequest request) {
        ConsultStudent consultStudent = findOwned(teacherId, consultStudentId);
        if (consultStudent.isReadOnly()) {
            throw new ConsultException(ConsultErrorCode.CONSULT_STUDENT_READ_ONLY);
        }
        consultStudent.update(values(request));
        // 응답의 수정 시각이 이번 저장 시각이 되도록 먼저 반영한다.
        consultStudentRepository.flush();
        return toSaveResponse(consultStudent);
    }

    private ConsultStudent findOwned(Long teacherId, Long consultStudentId) {
        return consultStudentRepository.findById(consultStudentId)
                .filter(found -> !found.isDeleted() && found.isOwnedBy(teacherId))
                .orElseThrow(() -> new ConsultException(ConsultErrorCode.CONSULT_STUDENT_NOT_FOUND));
    }

    // 이미 과외 중인 학생 (7.2.3): 내 수업 중 과외이고, 연결된 커리큘럼도 준비 중인 상담 학생도 없을 때만 받는다.
    // 이용권은 상담 학생마다 쓰므로 과외 하나에 준비 중인 상담 학생은 하나만 둔다. 고칠 때는 수정 · [다시 만들기]를 쓴다.
    private Tutoring findTarget(Long teacherId, Long tutoringId) {
        Tutoring target = tutoringRepository.findById(tutoringId)
                .filter(found -> !found.isDeleted() && found.getStatus() == TutoringStatus.ACTIVE
                        && found.getTeacher().getId().equals(teacherId))
                .orElseThrow(() -> new ConsultException(ConsultErrorCode.TARGET_TUTORING_NOT_FOUND));
        if (curriculumRepository.findByTutoringId(tutoringId).isPresent()) {
            throw new ConsultException(ConsultErrorCode.TARGET_TUTORING_HAS_CURRICULUM);
        }
        if (consultStudentRepository
                .findTopByTargetTutoringIdAndTutoringIsNullAndDeletedAtIsNullOrderByIdDesc(tutoringId).isPresent()) {
            throw new ConsultException(ConsultErrorCode.TARGET_TUTORING_IN_PROGRESS);
        }
        return target;
    }

    // 칩이면 기타 입력값을 버리고, 기타면 앞뒤 공백을 지운다. 학년도는 오늘 기준으로 남겨 학년이 해마다 오르게 한다.
    private ConsultStudent.Values values(ConsultStudentRequest request) {
        IntroChoice<PeriodChoice> period = request.period().toChoice();
        IntroChoice<FrequencyChoice> frequency = request.frequency().toChoice();
        IntroChoice<?> currentLevel = request.currentLevel().toChoice();
        boolean otherGrade = request.gradeLevel() == OTHER_GRADE;
        boolean otherSubject = request.subject() == Subject.OTHER;

        return ConsultStudent.Values.builder()
                .studentName(request.studentName().strip())
                .gradeLevel(request.gradeLevel())
                .gradeOther(otherGrade ? request.gradeOther().strip() : null)
                .gradeSchoolYear(SchoolYear.of(LocalDate.now(clock)))
                .subject(request.subject())
                .subjectOther(otherSubject ? request.subjectOther().strip() : null)
                .currentLevel(request.currentLevel().code())
                .currentLevelOther(currentLevel.other())
                .goals(request.goals().stream().map(IntroChoiceRequest::toChoice).toList())
                .upcomingExam(blankToNull(request.upcomingExam()))
                .periodLabel(period.other() != null ? period.other() : period.code().getLabel())
                .periodWeeks(ConsultPlanCalculator.periodWeeks(period.code(), period.other()))
                .frequencyLabel(frequency.other() != null ? frequency.other() : frequency.code().getLabel())
                .lessonsPerWeek(ConsultPlanCalculator.lessonsPerWeek(frequency.code(), frequency.other()))
                .consultMemo(blankToNull(request.consultMemo()))
                .build();
    }

    // 받은 커리큘럼 (한 번이라도 생성에 성공한 것). 없으면 null → 하단 버튼 [커리큘럼 초안 받기].
    private Long curriculumIdOf(Long consultStudentId) {
        return curriculumRepository.findByConsultStudentId(consultStudentId)
                .filter(curriculum -> curriculum.isGenerated() && curriculum.getDeletedAt() == null)
                .map(Curriculum::getId)
                .orElse(null);
    }

    private ConsultStudentSaveResponse toSaveResponse(ConsultStudent consultStudent) {
        return new ConsultStudentSaveResponse(consultStudent.getId(), curriculumIdOf(consultStudent.getId()),
                consultStudent.isReadOnly(),
                consultStudent.getUpdatedAt());
    }

    private static ConsultStudentResponse.Choice choice(String code, String other, String chipLabel) {
        return new ConsultStudentResponse.Choice(code, other, other != null ? other : chipLabel);
    }

    // 기간 · 횟수는 라벨만 저장하므로 기타면 라벨이 곧 입력값이다.
    private static ConsultStudentResponse.Choice labelChoice(String code, boolean other, String label) {
        return new ConsultStudentResponse.Choice(code, other ? label : null, label);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
