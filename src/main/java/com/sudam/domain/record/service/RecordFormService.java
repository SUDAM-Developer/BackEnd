package com.sudam.domain.record.service;

import com.sudam.domain.cycle.entity.Cycle;
import com.sudam.domain.cycle.enums.CycleStatus;
import com.sudam.domain.cycle.repository.CycleRepository;
import com.sudam.domain.record.dto.response.RecordFormResponse;
import com.sudam.domain.record.dto.response.RecordFormResponse.TextbookItem;
import com.sudam.domain.record.entity.SessionRecord;
import com.sudam.domain.record.exception.RecordException;
import com.sudam.domain.record.exception.code.RecordErrorCode;
import com.sudam.domain.record.repository.SessionProgressRepository;
import com.sudam.domain.record.repository.SessionRecordRepository;
import com.sudam.domain.record.repository.TextbookLastPosition;
import com.sudam.domain.session.enums.SessionStatus;
import com.sudam.domain.session.service.LessonCalendar;
import com.sudam.domain.session.service.LessonRef;
import com.sudam.domain.session.service.LessonSlot;
import com.sudam.domain.session.service.SlotCycle;
import com.sudam.domain.tutoring.entity.Textbook;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringPolicies;
import com.sudam.domain.tutoring.entity.TutoringPolicy;
import com.sudam.domain.tutoring.repository.TextbookRepository;
import com.sudam.domain.tutoring.repository.TutoringPolicyRepository;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

 // 회차 기록 화면 조회
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RecordFormService {

    private final TutoringRepository tutoringRepository;
    private final RecordLessonFinder recordLessonFinder;
    private final LessonCalendar lessonCalendar;
    private final CycleRepository cycleRepository;
    private final TutoringPolicyRepository tutoringPolicyRepository;
    private final TextbookRepository textbookRepository;
    private final SessionProgressRepository sessionProgressRepository;
    private final SessionRecordRepository sessionRecordRepository;

    /***
     * 함수 기능: 기록할 회차의 기록 화면 정보를 조회한다.
     * @param teacherId 로그인한 선생님 (= users.id)
     * @param tutoringId 과외 ID
     * @param ref sessionId 또는 (scheduleId, originalDate)
     * @return 기록 화면 정보
     */
    public RecordFormResponse getRecordForm(Long teacherId, Long tutoringId, LessonRef ref) {

        // 1. 과외 조회: 없거나 삭제됐거나 다른 선생님의 과외면 RECORD404_1.
        Tutoring tutoring = tutoringRepository.findById(tutoringId)
                .filter(found -> !found.isDeleted() && found.getTeacher().getId().equals(teacherId))
                .orElseThrow(() -> new RecordException(RecordErrorCode.TUTORING_NOT_FOUND));

        // 2. 회차 찾기: 기록할 예정 회차, 또는 sessionId로 연 기록한 회차(수정 모드)가 돌아온다.
        LessonSlot lesson = recordLessonFinder.findForForm(tutoring, ref);

        // 3. 사이클 확인: 진행 중 사이클이 없으면(수업 종료 등) 저장할 수 없으므로 RECORD409_2.
        Cycle inProgress = cycleRepository.findByTutoringIdAndStatus(tutoringId, CycleStatus.IN_PROGRESS)
                .orElseThrow(() -> new RecordException(RecordErrorCode.NO_IN_PROGRESS_CYCLE));

        // 4. 사이클 순번: 일정 탭과 같은 계산기로 구한다. 예측 범위(until)를 이 회차 날짜로 넘긴다.
        LocalDate date = lesson.date();
        SlotCycle cycle = lessonCalendar.timelines(List.of(tutoring), date).get(tutoringId).cycleOf(lesson);

        // 5. 휴강 시트 안내 문구: 진행 중 사이클에 적용되는 정책의 학생 당일 취소 인정 여부.
        boolean sameDayCancelRecognized = TutoringPolicies.applicableTo(
                        tutoringPolicyRepository.findAllByTutoringId(tutoringId), inProgress.getCycleNo())
                .map(TutoringPolicy::isSameDayCancelRecognized)
                .orElse(false);

        // 6. 교재 · 지난 숙제 · 저장된 기록을 모아 응답을 만든다.
        return RecordFormResponse.of(lesson, tutoring.getStudentName(), sameDayCancelRecognized, cycle,
                textbooksOf(tutoringId, date), previousHomeworkOf(tutoringId, date), recordOf(lesson));
    }

    /***
     * 함수 기능: 기록한 회차면 저장된 기록 · 진도를 읽어 수정 모드 기록을 만든다.
     * @param lesson 기록 화면에 연 회차
     * @return 저장된 기록. 기록 전 회차면 null
     */
    private RecordFormResponse.RecordDetail recordOf(LessonSlot lesson) {
        if (lesson.status() != SessionStatus.COMPLETED) {
            return null;
        }
        Long sessionId = lesson.sessionId();
        SessionRecord record = sessionRecordRepository.findBySessionId(sessionId)
                .orElseThrow(() -> new IllegalStateException("기록한 회차에 기록이 없습니다. sessionId=" + sessionId));
        return RecordFormResponse.RecordDetail.of(record,
                sessionProgressRepository.findAllBySessionIdOrderByTextbookId(sessionId));
    }

    /***
     * 함수 기능: 과외 교재마다 이 날짜보다 앞선 기록의 마지막 끝 진도를 붙인다.
     * @param tutoringId 과외 ID
     * @param date 기록할 회차 날짜
     * @return 교재 ID 순 교재 항목. 앞선 기록이 없는 교재는 교재의 시작 진도(textbooks.start_position)
     */
    private List<TextbookItem> textbooksOf(Long tutoringId, LocalDate date) {

        // 최근 회차부터 정렬되어 오므로 교재마다 처음 나온 값이 그 교재의 지난 끝 진도다.
        Map<Long, Integer> lastPositions = new HashMap<>();
        for (TextbookLastPosition row : sessionProgressRepository.findPositionsBefore(tutoringId, date)) {
            lastPositions.putIfAbsent(row.textbookId(), row.endPosition());
        }

        // 과외의 교재 전체를 ID 순으로 읽는다. 기록이 한 번도 없는 교재도 화면에 나와야 하므로
        // 진도 행이 아니라 교재 목록을 기준으로 응답을 만든다.
        List<Textbook> textbooks = textbookRepository.findAllByTutoringIdOrderById(tutoringId);
        return textbooks.stream()
                // 앞선 기록이 있는 교재는 그 끝 진도를, 없는 교재(첫 기록 · 새로 추가한 교재)는
                // 과외를 만들 때 입력한 시작 진도(기본 0)를 지난 진도로 쓴다. 화면은 이 값 + 1부터 진도를 제안한다.
                .map(textbook -> TextbookItem.of(textbook,
                        lastPositions.getOrDefault(textbook.getId(), textbook.getStartPosition())))
                .toList();
    }

    /***
     * 함수 기능: 이 날짜보다 앞선 직전 기록의 다음 숙제를 구한다.
     *          직전 기록에 숙제가 비어 있으면 '지난 숙제 없음'이라 더 이전 기록으로 거슬러 가지 않는다.
     * @param tutoringId 과외 ID
     * @param date 기록할 회차 날짜
     * @return 직전 기록의 다음 숙제. 앞선 기록이 없거나 숙제가 비었으면 null
     */
    private String previousHomeworkOf(Long tutoringId, LocalDate date) {
        return sessionRecordRepository.findPreviousHomework(tutoringId, date).orElse(null);
    }
}
