package com.sudam.domain.curriculum.service;

import com.sudam.domain.consult.entity.ConsultStudent;
import com.sudam.domain.curriculum.dto.CurriculumSuggestion;
import com.sudam.domain.curriculum.dto.response.CurriculumHandoffResponse;
import com.sudam.domain.curriculum.entity.Curriculum;
import com.sudam.domain.curriculum.entity.CurriculumTextbook;
import com.sudam.domain.curriculum.enums.CurriculumTextbookRole;
import com.sudam.domain.curriculum.exception.CurriculumException;
import com.sudam.domain.curriculum.exception.code.CurriculumErrorCode;
import com.sudam.domain.curriculum.repository.CurriculumRepository;
import com.sudam.domain.tutoring.dto.request.TutoringCreateRequest;
import com.sudam.domain.tutoring.service.GradeLabel;
import com.sudam.domain.tutoring.service.LastAccountService;
import com.sudam.domain.user.enums.Subject;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * [이 커리큘럼으로 과외 만들기] (11.4.3). 준비 카드 ③을 완료로 남기고 과외 만들기에 미리 채울 값을 돌려준다.
 * 실제 연결은 과외를 저장할 때({@code POST /tutorings}의 curriculumId) {@link CurriculumLinker}가 한다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CurriculumHandoffService {

    // 과외 만들기 요청과 같은 숫자 요일: 1 월 ~ 7 일.
    private static final Map<String, Integer> DAY_OF_WEEK = Map.of(
            "월", 1, "화", 2, "수", 3, "목", 4, "금", 5, "토", 6, "일", 7);
    // 과외 만들기 요청 제약에 맞춘다 (학년 기타 · 과목 기타는 10자).
    private static final int OTHER_MAX = 10;
    private static final int START_POSITION = 1;
    private static final int MAX_GRADE_LEVEL = 12;

    private final CurriculumRepository curriculumRepository;
    private final LastAccountService lastAccountService;
    private final Clock clock;

    /***
     * 함수 기능: 넘긴 시각을 처음 한 번만 남기고 미리 채울 값을 만든다. 여러 번 불러도 같은 값이다
     *          (과외 만들기 중간에 나갔다가 준비 카드 ④에서 다시 시작, 11.4.3).
     * @throws CurriculumException 없음 · 남의 것 · 생성 전(404_1) · 이미 과외로 만듦(409_3) · 생성 중(409_1) ·
     *                             수업 중인 과외용이라 새 과외를 만들 수 없음(409_5)
     */
    @Transactional
    public CurriculumHandoffResponse handOff(Long teacherId, Long curriculumId) {
        LocalDateTime now = LocalDateTime.now(clock);
        Curriculum curriculum = curriculumRepository.findByIdForUpdate(curriculumId)
                .filter(found -> found.getDeletedAt() == null && found.isGenerated()
                        && found.getTeacher().getId().equals(teacherId))
                .orElseThrow(() -> new CurriculumException(CurriculumErrorCode.CURRICULUM_NOT_FOUND));
        if (curriculum.isLinkedToTutoring()) {
            throw new CurriculumException(CurriculumErrorCode.ALREADY_HANDED_OFF);
        }
        if (curriculum.isGenerating(now)) {
            throw new CurriculumException(CurriculumErrorCode.GENERATING);
        }
        if (curriculum.getConsultStudent().activeTargetTutoringId() != null) {
            throw new CurriculumException(CurriculumErrorCode.FOR_EXISTING_TUTORING);
        }
        curriculum.handOff(now);

        ConsultStudent student = curriculum.getConsultStudent();
        CurriculumSuggestion suggestion = curriculum.getSuggestion();
        log.info("[커리큘럼 넘김] curriculumId={}, consultStudentId={}", curriculumId, student.getId());
        return new CurriculumHandoffResponse(
                curriculum.getId(),
                student.getId(),
                student(student, now),
                textbooks(curriculum),
                schedules(suggestion),
                new TutoringCreateRequest.Policy(suggestion.settlementLessons(), suggestion.paymentTiming(),
                        suggestion.feeExample()),
                lastAccountService.find(teacherId).account());
    }

    private static TutoringCreateRequest.Student student(ConsultStudent student, LocalDateTime now) {
        // 해가 바뀌어 고3을 넘긴 학생도 과외 만들기 제약(0~12)에 맞춘다. 화면에서 고칠 수 있다.
        int gradeLevel = Math.min(MAX_GRADE_LEVEL, GradeLabel.currentLevel(student.getGradeLevel(),
                student.getGradeSchoolYear(), now.toLocalDate()));
        return TutoringCreateRequest.Student.builder()
                .name(student.getStudentName())
                .gradeLevel(gradeLevel)
                .gradeOther(CurriculumRule.cut(student.getGradeOther(), OTHER_MAX))
                .subjects(List.of(student.getSubject()))
                .subjectOther(student.getSubject() == Subject.OTHER
                        ? CurriculumRule.cut(student.getSubjectOther(), OTHER_MAX) : null)
                .build();
    }

    // 고른 주교재를 먼저, 그다음 부교재 (데모와 같이 2권). 시작 진도는 1.
    private static List<TutoringCreateRequest.TextbookItem> textbooks(Curriculum curriculum) {
        Stream<CurriculumTextbook> main = curriculum.getTextbooks().stream()
                .filter(textbook -> textbook.getRole() == CurriculumTextbookRole.MAIN_CANDIDATE
                        && textbook.isSelected());
        Stream<CurriculumTextbook> sub = curriculum.getTextbooks().stream()
                .filter(textbook -> textbook.getRole() == CurriculumTextbookRole.SUB);
        return Stream.concat(main, sub)
                .map(textbook -> new TutoringCreateRequest.TextbookItem(textbook.getName(),
                        textbook.getProgressUnit(), textbook.getCustomUnitLabel(), START_POSITION))
                .toList();
    }

    private static List<TutoringCreateRequest.ScheduleItem> schedules(CurriculumSuggestion suggestion) {
        LocalTime start = LocalTime.parse(suggestion.startTime());
        LocalTime end = LocalTime.parse(suggestion.endTime());
        return suggestion.days().stream()
                .map(day -> new TutoringCreateRequest.ScheduleItem(DAY_OF_WEEK.get(day), start, end))
                .toList();
    }
}
