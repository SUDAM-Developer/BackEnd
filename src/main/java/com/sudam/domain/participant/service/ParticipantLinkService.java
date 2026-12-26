package com.sudam.domain.participant.service;

import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.ParticipantRole;
import com.sudam.domain.participant.exception.ParticipantException;
import com.sudam.domain.participant.exception.code.ParticipantErrorCode;
import com.sudam.domain.participant.repository.ParticipantRepository;
import com.sudam.domain.push.service.PushNotificationService;
import com.sudam.domain.share.entity.LinkShare;
import com.sudam.domain.share.repository.LinkShareRepository;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.service.GradeLabel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ParticipantLinkService {

    // 보호자 동의가 필요한 학년 상한 (중2, 만 14세 미만). 학생 숙제 · 초대 차단과 같은 기준이다.
    private static final int GUARDIAN_CONSENT_MAX_GRADE = 8;

    private final ParticipantRepository participantRepository;
    private final LinkShareRepository linkShareRepository;
    private final PushNotificationService pushNotificationService;
    private final Clock clock;

    /***
     * 함수 기능: 링크 토큰으로 학부모 참여자를 찾는다. 과외 · 선생님을 함께 가져온다.
     * @param linkToken 링크 토큰 원문
     * @return 링크가 유효한 학부모
     */
    public Participant resolveParent(String linkToken) {
        LocalDateTime now = LocalDateTime.now(clock);
        return participantRepository.findWithTutoringByLinkToken(linkToken)
                .filter(participant -> isOpenParentLink(participant, now))
                .orElseThrow(() -> new ParticipantException(ParticipantErrorCode.LINK_NOT_FOUND));
    }

    /***
     * 함수 기능: 학부모 링크가 지금 열리는 상태인지 확인한다. 링크 토큰이 아닌 다른 열쇠(캘린더 구독 토큰)로
     *          학부모 화면 데이터를 내보낼 때도 같은 기준을 쓴다.
     * @param participant 확인할 참여자 (과외를 읽는다)
     * @param now 지금 시각
     * @return 삭제 안 됨 · 과외 삭제 안 됨 · 선생님 탈퇴 안 함 · 만료 전 · 학부모면 true
     */
    public boolean isOpenParentLink(Participant participant, LocalDateTime now) {
        return isOpenLink(participant, now) && participant.getRole() == ParticipantRole.PARENT;
    }

    // 학생 링크 토큰으로 학생 참여자를 찾는다. 열림 기준은 학부모와 같고 역할만 다르다 (#167).
    public Participant resolveStudent(String linkToken) {
        LocalDateTime now = LocalDateTime.now(clock);
        return participantRepository.findWithTutoringByLinkToken(linkToken)
                .filter(participant -> isOpenLink(participant, now)
                        && participant.getRole() == ParticipantRole.STUDENT)
                .orElseThrow(() -> new ParticipantException(ParticipantErrorCode.LINK_NOT_FOUND));
    }

    // 역할과 상관없는 링크 열림 기준: 참여자 · 과외 삭제 안 됨, 만료 전.
    private boolean isOpenLink(Participant participant, LocalDateTime now) {
        return participant.getRemovedAt() == null
                && !participant.getTutoring().isDeleted()
                // 탈퇴 처리가 참여자 · 과외를 함께 지우지만, 그 전에 탈퇴한 선생님의 링크도 닫는다.
                && !participant.getTutoring().getTeacher().getUser().isWithdrawn()
                // 진행 중인 과외는 만료가 없고(NULL), 수업을 마치면 종료일 + 30일까지만 열린다.
                && (participant.getLinkExpiresAt() == null || participant.getLinkExpiresAt().isAfter(now));
    }

    /***
     * 함수 기능: 학부모 · 학생이 링크를 처음 열면 초대 수락(AGREED)으로 바꾸고 발송 기록에 '초대 수락'을 남긴다.
     *          링크 조회 API가 resolveParent · resolveStudent 다음에 호출한다. 이미 수락했거나 거부(REJECTED)면 아무것도 하지 않는다.
     *          만 14세 미만 학생은 보호자 동의가 있을 때만 수락한다 (보호자 동의 = 초대 수락).
     * @param participant resolveParent · resolveStudent로 찾은 참여자
     */
    @Transactional
    public void acceptInvite(Participant participant) {
        LocalDateTime now = LocalDateTime.now(clock);
        // 만 14세 미만 학생은 보호자 동의가 곧 초대 수락이라, 동의가 없으면 링크를 열어도 수락하지 않는다 (동의 철회 뒤 재수락 방지).
        if (awaitsGuardianConsent(participant, now.toLocalDate())) {
            return;
        }
        // 바뀐 행이 있을 때만 첫 수락이다. 동시에 열려도 한 요청만 1행을 바꾸므로 기록은 1건만 남는다.
        if (participantRepository.acceptInvite(participant.getId(), now) == 1) {
            linkShareRepository.save(LinkShare.inviteAccepted(participant, now));
            // 첫 수락일 때만 선생님께 알린다 (같은 링크를 다시 열면 바뀐 행이 0이라 보내지 않는다).
            notifyInviteAccepted(participant);
        }
    }

    // 보호자 동의를 기다리는 학생인지: 현재 학년 초1~중2이고 아직 동의(guardian_consent_at)가 없다. 학년 '기타'(0)는 나이를 알 수 없어 제외한다.
    private static boolean awaitsGuardianConsent(Participant participant, LocalDate today) {
        if (participant.getRole() != ParticipantRole.STUDENT || participant.getGuardianConsentAt() != null) {
            return false;
        }
        Tutoring tutoring = participant.getTutoring();
        int grade = GradeLabel.currentLevel(tutoring.getGradeLevel(), tutoring.getGradeSchoolYear(), today);
        return grade >= 1 && grade <= GUARDIAN_CONSENT_MAX_GRADE;
    }

    // 학생은 호칭(label)이 없어 학부모 문구에 넣으면 NPE가 나므로 학생 문구로 보낸다.
    private void notifyInviteAccepted(Participant participant) {
        Long teacherId = participant.getTutoring().getTeacher().getId();
        String studentName = participant.getTutoring().getStudentName();
        if (participant.getRole() == ParticipantRole.STUDENT) {
            pushNotificationService.studentInviteAccepted(teacherId, studentName);
            return;
        }
        pushNotificationService.inviteAccepted(teacherId, studentName, participant.getLabel());
    }
}
