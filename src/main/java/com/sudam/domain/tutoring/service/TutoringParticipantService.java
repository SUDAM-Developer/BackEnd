package com.sudam.domain.tutoring.service;

import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.ParticipantRole;
import com.sudam.domain.participant.repository.ParticipantRepository;
import com.sudam.domain.participant.service.LinkTokenGenerator;
import com.sudam.domain.schedule.service.CalendarSubscriptionService;
import com.sudam.domain.tutoring.dto.response.StudentPhoneResponse;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.enums.TutoringStatus;
import com.sudam.domain.tutoring.exception.TutoringException;
import com.sudam.domain.tutoring.exception.code.TutoringErrorCode;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 학생 상세 '받는 사람' 카드: 링크 끄기, 학생 번호 추가 · 수정.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TutoringParticipantService {

    private final TutoringRepository tutoringRepository;
    private final ParticipantRepository participantRepository;
    private final LinkTokenGenerator linkTokenGenerator;
    private final CalendarSubscriptionService calendarSubscriptionService;
    private final Clock clock;

    /***
     * 함수 기능: 받는 사람의 링크를 끈다 (토큰 폐기). 끈 링크는 열리지 않고 그 사람에게는 카톡을 만들 수 없다.
     * @throws TutoringException 과외 없음(404_2) · 이 과외의 받는 사람이 아님(404_4)
     */
    @Transactional
    public void revokeLink(Long teacherId, Long tutoringId, Long participantId) {
        findOwned(teacherId, tutoringId);
        Participant participant = participantRepository.findById(participantId)
                .filter(found -> found.getRemovedAt() == null && found.getTutoring().getId().equals(tutoringId))
                .orElseThrow(() -> new TutoringException(TutoringErrorCode.PARTICIPANT_NOT_FOUND));
        participant.revokeLinkToken();
        // 링크를 끄면 그 사람이 받아 둔 캘린더 구독 주소로도 일정이 보이지 않게 함께 폐기한다.
        calendarSubscriptionService.revokeForParticipant(participantId);
        log.info("[링크 끄기] tutoringId={}, participantId={}", tutoringId, participantId);
    }

    /***
     * 함수 기능: 끈 링크를 새 토큰으로 다시 발급한다. 예전 링크는 계속 열리지 않고, 초대 수락 · 동의 상태는 그대로 둔다.
     * @throws TutoringException 과외 없음(404_2) · 종료(409_2) · 이 과외의 받는 사람이 아님(404_4) · 링크가 켜져 있음(409_6)
     */
    @Transactional
    public void reissueLink(Long teacherId, Long tutoringId, Long participantId) {
        Tutoring tutoring = findOwned(teacherId, tutoringId);
        if (tutoring.getStatus() == TutoringStatus.ENDED) {
            throw new TutoringException(TutoringErrorCode.TUTORING_ENDED);
        }
        // 두 번 눌러도 토큰을 두 번 바꾸지 않게 받는 사람 행을 잠근다.
        Participant participant = participantRepository.findByIdForUpdate(participantId)
                .filter(found -> found.getRemovedAt() == null && found.getTutoring().getId().equals(tutoringId))
                .orElseThrow(() -> new TutoringException(TutoringErrorCode.PARTICIPANT_NOT_FOUND));
        if (participant.getLinkToken() != null) {
            throw new TutoringException(TutoringErrorCode.LINK_ALREADY_ACTIVE);
        }
        participant.issueLinkToken(linkTokenGenerator.generate(), LocalDateTime.now(clock));
        log.info("[링크 다시 발급] tutoringId={}, participantId={}", tutoringId, participantId);
    }

    /***
     * 함수 기능: 학생 번호를 저장한다. 학생 받는 사람이 없으면 만들고 링크를 발급하고, 있으면 번호만 바꾼다.
     *          과외 행을 잠가 동시에 저장해도 학생 행이 둘 생기지 않게 한다.
     * @throws TutoringException 과외 없음(404_2) · 종료(409_2) · 학부모 번호와 같음(400_3)
     */
    @Transactional
    public StudentPhoneResponse saveStudentPhone(Long teacherId, Long tutoringId, String phone) {
        Tutoring tutoring = tutoringRepository.findByIdForUpdate(tutoringId)
                .filter(found -> !found.isDeleted() && found.getTeacher().getId().equals(teacherId))
                .orElseThrow(() -> new TutoringException(TutoringErrorCode.TUTORING_NOT_FOUND));
        if (tutoring.getStatus() == TutoringStatus.ENDED) {
            throw new TutoringException(TutoringErrorCode.TUTORING_ENDED);
        }
        List<Participant> participants = participantRepository.findAllByTutoringIdAndRemovedAtIsNullOrderById(
                tutoringId);
        if (participants.stream().anyMatch(participant -> participant.getRole() == ParticipantRole.PARENT
                && phone.equals(participant.getPhone()))) {
            throw new TutoringException(TutoringErrorCode.DUPLICATE_PHONE);
        }

        Optional<Participant> existing = participants.stream()
                .filter(participant -> participant.getRole() == ParticipantRole.STUDENT)
                .findFirst();
        Participant student = existing.orElseGet(() -> {
            Participant created = Participant.createStudent(tutoring, phone);
            created.issueLinkToken(linkTokenGenerator.generate(), LocalDateTime.now(clock));
            return participantRepository.save(created);
        });
        existing.ifPresent(found -> found.changePhone(phone));
        log.info("[학생 번호 저장] tutoringId={}, participantId={}, created={}", tutoringId, student.getId(),
                existing.isEmpty());
        return new StudentPhoneResponse(student.getId());
    }

    /***
     * 함수 기능: 학부모 번호를 바꾼다. 링크 · 초대 수락 상태는 그대로 둔다 (3차 QA).
     *          학생 번호 저장과 같이 과외 행을 잠가 동시에 바꿔도 번호 중복 검사가 어긋나지 않게 한다.
     * @throws TutoringException 과외 없음(404_2) · 종료(409_2) · 이 과외의 학부모가 아님(404_4) · 다른 받는 사람 번호와 같음(400_3)
     */
    @Transactional
    public void changeParentPhone(Long teacherId, Long tutoringId, Long participantId, String phone) {
        Tutoring tutoring = tutoringRepository.findByIdForUpdate(tutoringId)
                .filter(found -> !found.isDeleted() && found.getTeacher().getId().equals(teacherId))
                .orElseThrow(() -> new TutoringException(TutoringErrorCode.TUTORING_NOT_FOUND));
        if (tutoring.getStatus() == TutoringStatus.ENDED) {
            throw new TutoringException(TutoringErrorCode.TUTORING_ENDED);
        }
        List<Participant> participants = participantRepository.findAllByTutoringIdAndRemovedAtIsNullOrderById(
                tutoringId);
        Participant parent = participants.stream()
                .filter(participant -> participant.getId().equals(participantId)
                        && participant.getRole() == ParticipantRole.PARENT)
                .findFirst()
                .orElseThrow(() -> new TutoringException(TutoringErrorCode.PARTICIPANT_NOT_FOUND));
        if (participants.stream().anyMatch(participant -> !participant.getId().equals(participantId)
                && phone.equals(participant.getPhone()))) {
            throw new TutoringException(TutoringErrorCode.DUPLICATE_PHONE);
        }
        parent.changePhone(phone);
        log.info("[학부모 번호 수정] tutoringId={}, participantId={}", tutoringId, participantId);
    }

    private Tutoring findOwned(Long teacherId, Long tutoringId) {
        return tutoringRepository.findById(tutoringId)
                .filter(found -> !found.isDeleted() && found.getTeacher().getId().equals(teacherId))
                .orElseThrow(() -> new TutoringException(TutoringErrorCode.TUTORING_NOT_FOUND));
    }
}
