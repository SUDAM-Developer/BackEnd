package com.sudam.domain.share.service.message;

import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.ParticipantRole;
import com.sudam.domain.participant.repository.ParticipantRepository;
import com.sudam.domain.share.dto.request.CreateShareRequest;
import com.sudam.domain.share.enums.ShareKind;
import com.sudam.domain.share.exception.ShareException;
import com.sudam.domain.share.exception.code.ShareErrorCode;
import com.sudam.domain.share.service.ShareLinkFactory;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.service.GradeLabel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Set;

// 과외 초대(INVITE) · 초대 다시(INVITE_RESEND): 링크 루트(L-07 수업 계획서 · 과외 안내)로 보낸다. 학생에게도 보낼 수 있다.
// 원인 데이터가 없어 sourceId를 받지 않는다 (보내도 무시).
@Component
@RequiredArgsConstructor
public class InviteShareMessageStrategy implements ShareMessageStrategy {

    private static final String INVITE_BUTTON = "수업계획서 보기";
    private static final String STUDENT_INVITE_BUTTON = "수업 보기";
    // 만 14세 미만은 보호자 동의 전에 학생에게 초대를 보내지 않는다.
    private static final int GUARDIAN_CONSENT_MAX_GRADE = 8;

    private final ParticipantRepository participantRepository;
    private final ShareRecipientFinder recipientFinder;
    private final ShareLinkFactory shareLinkFactory;
    private final Clock clock;

    @Override
    public Set<ShareKind> kinds() {
        return Set.of(ShareKind.INVITE, ShareKind.INVITE_RESEND);
    }

    @Override
    public boolean requiresSourceId() {
        return false;
    }

    @Override
    public ShareDraft create(Long teacherId, CreateShareRequest request) {
        // 받는 사람의 과외로 선생님 본인 과외인지 확인.
        Tutoring tutoring = participantRepository.findById(request.participantId())
                .map(Participant::getTutoring)
                .filter(found -> ShareRecipientFinder.isOwnedBy(found, teacherId))
                .orElseThrow(() -> new ShareException(ShareErrorCode.RECIPIENT_NOT_FOUND));
        Participant recipient = recipientFinder.find(tutoring, request.participantId(),
                Set.of(ParticipantRole.PARENT, ParticipantRole.STUDENT));

        // 과외 학생이 만 14세 미만이고 보호자 동의를 받지 못했다면 초대 발송 불가
        boolean student = recipient.getRole() == ParticipantRole.STUDENT;
        if (student && needsGuardianConsent(tutoring) && recipient.getGuardianConsentAt() == null) {
            throw new ShareException(ShareErrorCode.STUDENT_INVITE_BLOCKED);
        }

        String invited = tutoring.getTeacher().getName() + " 선생님이 " + tutoring.getStudentName() + " 학생 과외에 초대했습니다. ";
        return ShareDraft.builder()
                .recipient(recipient)
                .url(shareLinkFactory.rootUrl(recipient))
                .title("과외 초대")
                // 학생 링크에는 금액 · 수업 계획서가 없어 학생에게는 다음 수업만 안내한다 (피그마에 학생 예시 없음, #167 가안).
                .description(student
                        ? invited + "다음 수업 일정을 여기서 확인하세요."
                        : invited + "첫 수업 전에 수업 계획서를 확인해주세요. 회차, 근황, 일정, 교육비를 여기서 확인하세요.")
                .buttonTitle(student ? STUDENT_INVITE_BUTTON : INVITE_BUTTON)
                .build();
    }

    private boolean needsGuardianConsent(Tutoring tutoring) {
        int grade = GradeLabel.currentLevel(tutoring.getGradeLevel(), tutoring.getGradeSchoolYear(), LocalDate.now(clock));
        return grade >= 1 && grade <= GUARDIAN_CONSENT_MAX_GRADE;
    }
}
