package com.sudam.domain.schedule.service;

import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.NotificationConsent;
import com.sudam.domain.participant.repository.ParticipantRepository;
import com.sudam.domain.schedule.dto.request.TeacherEventRequest;
import com.sudam.domain.schedule.dto.response.TeacherEventResponse;
import com.sudam.domain.schedule.entity.TeacherEvent;
import com.sudam.domain.schedule.exception.ScheduleException;
import com.sudam.domain.schedule.exception.code.ScheduleErrorCode;
import com.sudam.domain.schedule.repository.TeacherEventRepository;
import com.sudam.domain.share.entity.LinkShare;
import com.sudam.domain.share.repository.LinkShareRepository;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.enums.TutoringStatus;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.repository.TeacherProfileRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * 선생님 일정 추가 · 수정 · 삭제 (5.1.3). 회차 · 정산에는 영향이 없다.
 * 공유를 켜면 초대를 수락한 학부모마다 발송 기록 '일정 공유'를 남긴다 (ERD teacher_events).
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TeacherEventService {

    private final TeacherEventRepository eventRepository;
    private final TeacherProfileRepository teacherProfileRepository;
    private final TutoringRepository tutoringRepository;
    private final ParticipantRepository participantRepository;
    private final LinkShareRepository linkShareRepository;
    private final Clock clock;

    /***
     * 함수 기능: 일정을 추가한다.
     * @throws ScheduleException 학생이 내 수업 중 과외가 아님(404_1) · 프로필 없음(404_3) · 학부모 링크 없이 공유(409_1)
     */
    @Transactional
    public TeacherEventResponse create(Long teacherId, TeacherEventRequest request) {
        TeacherProfile teacher = teacherProfileRepository.findById(teacherId)
                .orElseThrow(() -> new ScheduleException(ScheduleErrorCode.TEACHER_PROFILE_NOT_FOUND));
        Tutoring tutoring = activeTutoringOrNull(teacherId, request.tutoringId());
        List<Participant> parents = parentsToShare(tutoring, request.shareWithParent());

        TeacherEvent event = eventRepository.save(TeacherEvent.create(teacher, tutoring, request.category(),
                request.normalizedCategoryOther(), request.date(), request.normalizedMemo(),
                request.shareWithParent()));
        recordShares(parents, event);
        log.info("[일정 추가] eventId={}", event.getId());
        return TeacherEventResponse.from(event);
    }

    /***
     * 함수 기능: 일정을 고친다. 공유가 새로 켜졌거나 공유 중에 학생이 바뀌면 발송 기록을 다시 남긴다.
     * @throws ScheduleException 일정 없음(404_2) · 학생이 내 수업 중 과외가 아님(404_1) · 학부모 링크 없이 공유(409_1)
     */
    @Transactional
    public TeacherEventResponse update(Long teacherId, Long eventId, TeacherEventRequest request) {
        TeacherEvent event = findOwnEvent(teacherId, eventId);
        Tutoring tutoring = activeTutoringOrNull(teacherId, request.tutoringId());
        List<Participant> parents = parentsToShare(tutoring, request.shareWithParent());

        boolean alreadySharedToSameStudent = event.isShareWithParent() && event.getTutoring() != null
                && tutoring != null && Objects.equals(event.getTutoring().getId(), tutoring.getId());
        event.update(tutoring, request.category(), request.normalizedCategoryOther(), request.date(),
                request.normalizedMemo(), request.shareWithParent());
        if (!alreadySharedToSameStudent) {
            recordShares(parents, event);
        }
        return TeacherEventResponse.from(event);
    }

    /***
     * 함수 기능: 일정을 지운다 (논리 삭제). 달력 · 캘린더 피드 · 학부모 링크에서 사라진다.
     * @throws ScheduleException 일정 없음(404_2)
     */
    @Transactional
    public void delete(Long teacherId, Long eventId) {
        findOwnEvent(teacherId, eventId).delete(LocalDateTime.now(clock));
        log.info("[일정 삭제] eventId={}", eventId);
    }

    private TeacherEvent findOwnEvent(Long teacherId, Long eventId) {
        return eventRepository.findById(eventId)
                .filter(event -> event.isOwnedBy(teacherId) && !event.isDeleted())
                .orElseThrow(() -> new ScheduleException(ScheduleErrorCode.EVENT_NOT_FOUND));
    }

    // 일정에 붙일 학생은 내 수업 중 과외만 고를 수 있다 (시트의 학생 칩 = 수업 중인 학생).
    private Tutoring activeTutoringOrNull(Long teacherId, Long tutoringId) {
        if (tutoringId == null) {
            return null;
        }
        return tutoringRepository.findById(tutoringId)
                .filter(tutoring -> tutoring.getTeacher().getId().equals(teacherId)
                        && tutoring.getStatus() == TutoringStatus.ACTIVE && tutoring.getDeletedAt() == null)
                .orElseThrow(() -> new ScheduleException(ScheduleErrorCode.TUTORING_NOT_FOUND));
    }

    // 공유를 켰으면 초대를 수락한 학부모가 1명 이상이어야 한다 (시트는 수락한 학부모가 없는 학생의 스위치를 막는다).
    // 수락 전 학부모에게는 발송 기록 '보냄'을 남기지 않는다.
    private List<Participant> parentsToShare(Tutoring tutoring, boolean share) {
        if (!share || tutoring == null) {
            return List.of();
        }
        List<Participant> parents = participantRepository.findShareableParents(List.of(tutoring.getId())).stream()
                .filter(parent -> parent.getNotificationConsent() == NotificationConsent.AGREED)
                .toList();
        if (parents.isEmpty()) {
            throw new ScheduleException(ScheduleErrorCode.PARENT_LINK_REQUIRED);
        }
        return parents;
    }

    private void recordShares(List<Participant> parents, TeacherEvent event) {
        if (parents.isEmpty()) {
            return;
        }
        LocalDateTime now = LocalDateTime.now(clock);
        linkShareRepository.saveAll(parents.stream()
                .map(parent -> LinkShare.eventShared(parent, event.getId(), now))
                .toList());
    }
}
