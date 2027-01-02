package com.sudam.domain.record.service;

import com.sudam.domain.cycle.entity.Cycle;
import com.sudam.domain.cycle.enums.CycleStatus;
import com.sudam.domain.cycle.repository.CycleRepository;
import com.sudam.domain.record.dto.response.RecordFormResponse;
import com.sudam.domain.record.dto.response.RecordFormResponse.CycleSummary;
import com.sudam.domain.record.dto.response.RecordFormResponse.NearbyLesson;
import com.sudam.domain.record.dto.response.RecordFormResponse.TextbookItem;
import com.sudam.domain.record.entity.SessionRecord;
import com.sudam.domain.record.exception.RecordException;
import com.sudam.domain.record.exception.code.RecordErrorCode;
import com.sudam.domain.record.repository.SessionProgressRepository;
import com.sudam.domain.record.repository.SessionRecordRepository;
import com.sudam.domain.record.repository.TextbookLastPosition;
import com.sudam.domain.session.enums.SessionStatus;
import com.sudam.domain.session.enums.SessionType;
import com.sudam.domain.session.repository.SessionRepository;
import com.sudam.domain.session.service.LessonCalendar;
import com.sudam.domain.session.service.LessonRef;
import com.sudam.domain.session.service.LessonSlot;
import com.sudam.domain.session.service.SlotCycle;
import com.sudam.domain.tutoring.entity.Textbook;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringPolicies;
import com.sudam.domain.tutoring.entity.TutoringPolicy;
import com.sudam.domain.tutoring.enums.TutoringStatus;
import com.sudam.domain.tutoring.repository.TextbookRepository;
import com.sudam.domain.tutoring.repository.TutoringPolicyRepository;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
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
    private final SessionRepository sessionRepository;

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

        // 3. 사이클 순번: 일정 탭과 같은 계산기로 구한다. 예측 범위(until)를 이 회차 날짜로 넘긴다.
        LocalDate date = lesson.date();
        SlotCycle cycle = lessonCalendar.timelines(List.of(tutoring), date).get(tutoringId).cycleOf(lesson);

        // 4. 휴강 시트 안내 문구: 종료한 과외는 기록 보기만 하므로 휴강 시트가 없어 false다.
        boolean sameDayCancelRecognized = tutoring.getStatus() != TutoringStatus.ENDED
                && isSameDayCancelRecognized(tutoringId);

        // 5. 교재 · 지난 숙제 · 저장된 기록을 모아 응답을 만든다.
        return RecordFormResponse.of(lesson, tutoring.getStudentName(), sameDayCancelRecognized, cycle,
                textbooksOf(tutoringId, date), previousHomeworkOf(tutoringId, date), recordOf(lesson));
    }

    // 진행 중 사이클에 적용되는 정책의 학생 당일 취소 인정 여부. 진행 중 사이클이 없으면 저장할 수 없으므로 RECORD409_2.
    private boolean isSameDayCancelRecognized(Long tutoringId) {
        Cycle inProgress = cycleRepository.findByTutoringIdAndStatus(tutoringId, CycleStatus.IN_PROGRESS)
                .orElseThrow(() -> new RecordException(RecordErrorCode.NO_IN_PROGRESS_CYCLE));
        return TutoringPolicies.applicableTo(tutoringPolicyRepository.findAllByTutoringId(tutoringId),
                        inProgress.getCycleNo())
                .map(TutoringPolicy::isSameDayCancelRecognized)
                .orElse(false);
    }

    /***
     * 함수 기능: 고른 날짜로 기록 화면을 연다 (T-10 날짜 탭). 추가 회차 기준 화면에, [덮어쓰기] · [그 수업으로] 질문에 쓸
     *          그날 기록한 회차와 ±3일 안 가장 가까운 미기록 정규 회차를 함께 담는다.
     * @param teacherId 로그인한 선생님 (= users.id)
     * @param tutoringId 과외 ID
     * @param date 고른 기록 날짜
     * @return 기록 화면 정보
     */
    public RecordFormResponse getRecordFormByDate(Long teacherId, Long tutoringId, LocalDate date) {

        // 1. 과외 조회 · 과외 시작 전 날짜(RECORD400_5) · 정산 날짜 검사(RECORD409_4) · 진행 중 사이클(RECORD409_2)
        Tutoring tutoring = tutoringRepository.findById(tutoringId)
                .filter(found -> !found.isDeleted() && found.getTeacher().getId().equals(teacherId))
                .orElseThrow(() -> new RecordException(RecordErrorCode.TUTORING_NOT_FOUND));
        recordLessonFinder.checkNotBeforeStart(tutoring, date);
        recordLessonFinder.checkNotSettled(tutoring, date);
        Cycle inProgress = cycleRepository.findByTutoringIdAndStatus(tutoringId, CycleStatus.IN_PROGRESS)
                .orElseThrow(() -> new RecordException(RecordErrorCode.NO_IN_PROGRESS_CYCLE));

        // 2. 사이클 현황: 추가 회차는 일정에 없어 계산기 번호가 없으므로 진행 중 사이클의 인정 수로 센다.
        TutoringPolicy policy = TutoringPolicies.applicableTo(
                        tutoringPolicyRepository.findAllByTutoringId(tutoringId), inProgress.getCycleNo())
                .orElseThrow(() -> new IllegalStateException("적용할 과외 정책이 없습니다. tutoringId=" + tutoringId));
        CycleSummary cycle = CycleSummary.builder()
                .cycleNo(inProgress.getCycleNo())
                .recognizedCount(sessionRepository.findRecognizedInCycle(inProgress.getId()).size())
                .settlementSessionCount(policy.getSettlementSessionCnt())
                .build();

        // 3. 질문에 쓸 회차: ±3일 회차를 한 번에 펼쳐 그날 기록한 회차와 가장 가까운 미기록 정규 회차를 고른다.
        //    펼친 목록이 날짜순이라, 거리가 같으면 min이 앞 날짜를 남긴다.
        List<LessonSlot> lessons = lessonCalendar.lessonsOf(List.of(tutoring),
                date.minusDays(RecordLessonFinder.MAX_MOVE_DAYS), date.plusDays(RecordLessonFinder.MAX_MOVE_DAYS));
        Long sameDayRecordSessionId = lessons.stream()
                .filter(lesson -> lesson.date().equals(date) && lesson.status() == SessionStatus.COMPLETED)
                .map(LessonSlot::sessionId)
                .findFirst()
                .orElse(null);
        NearbyLesson nearbyLesson = lessons.stream()
                .filter(lesson -> lesson.status() == SessionStatus.SCHEDULED && lesson.sessionType() == SessionType.REGULAR)
                .min(Comparator.comparingLong(lesson -> Math.abs(ChronoUnit.DAYS.between(date, lesson.date()))))
                .map(NearbyLesson::from)
                .orElse(null);

        return RecordFormResponse.ofDate(date, tutoring.getStudentName(), policy.isSameDayCancelRecognized(), cycle,
                textbooksOf(tutoringId, date), previousHomeworkOf(tutoringId, date),
                sameDayRecordSessionId, nearbyLesson);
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
