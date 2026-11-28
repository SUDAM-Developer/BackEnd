package com.sudam.domain.tutoring.service;

import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.repository.ParticipantRepository;
import com.sudam.domain.session.service.CycleTimeline;
import com.sudam.domain.session.service.LessonCalendar;
import com.sudam.domain.tutoring.dto.response.TutoringListResponse;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringSchedule;
import com.sudam.domain.tutoring.enums.TutoringListStatus;
import com.sudam.domain.tutoring.enums.TutoringStatus;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import com.sudam.domain.tutoring.repository.TutoringScheduleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

// 학생 탭 카드 목록. 일정 · 사이클 · 학부모를 과외 id IN 쿼리로 묶어, 과외 수와 상관없이 같은 수의 쿼리로 끝낸다.
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TutoringListService {

    private final TutoringRepository tutoringRepository;
    private final TutoringScheduleRepository tutoringScheduleRepository;
    private final ParticipantRepository participantRepository;
    private final LessonCalendar lessonCalendar;
    private final Clock clock;

    /***
     * 함수 기능: 선생님 본인의 과외(삭제 제외)를 status 필터로 모아 카드 목록으로 돌려준다.
     * @param teacherId 선생님 사용자 id
     * @param status ACTIVE · ENDED · ALL
     * @return 수업 중 과외 수와 카드 목록 (tutoringId 오름차순)
     */
    public TutoringListResponse find(Long teacherId, TutoringListStatus status) {
        List<Tutoring> tutorings = tutoringRepository
                .findAllByTeacherIdAndStatusInAndDeletedAtIsNullOrderById(teacherId, status.statuses());
        long activeCount = tutoringRepository.countByTeacherIdAndStatusAndDeletedAtIsNull(teacherId,
                TutoringStatus.ACTIVE);
        if (tutorings.isEmpty()) {
            return new TutoringListResponse(activeCount, List.of());
        }

        LocalDate today = LocalDate.now(clock);
        List<Long> tutoringIds = tutorings.stream().map(Tutoring::getId).toList();
        Map<Long, CycleTimeline> timelines = lessonCalendar.timelines(tutorings);
        // 시간 변경으로 끝난 옛 일정 · 앞으로 바뀔 일정은 빼고 오늘 적용 중인 일정만 카드에 보여 준다.
        Map<Long, List<TutoringSchedule>> schedules = tutoringScheduleRepository
                .findEffectiveIn(tutoringIds, today, today).stream()
                .collect(Collectors.groupingBy(schedule -> schedule.getTutoring().getId()));
        Map<Long, List<Participant>> parents = participantRepository.findActiveParents(tutoringIds).stream()
                .collect(Collectors.groupingBy(parent -> parent.getTutoring().getId()));

        List<TutoringListResponse.Item> items = tutorings.stream()
                .map(tutoring -> TutoringListResponse.Item.of(tutoring,
                        schedules.getOrDefault(tutoring.getId(), List.of()),
                        timelines.get(tutoring.getId()),
                        parents.getOrDefault(tutoring.getId(), List.of()),
                        today))
                .toList();
        return new TutoringListResponse(activeCount, items);
    }
}
