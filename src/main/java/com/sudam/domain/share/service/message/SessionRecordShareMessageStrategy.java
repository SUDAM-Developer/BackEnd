package com.sudam.domain.share.service.message;

import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.ParticipantRole;
import com.sudam.domain.record.entity.SessionRecord;
import com.sudam.domain.record.repository.SessionRecordRepository;
import com.sudam.domain.share.dto.request.CreateShareRequest;
import com.sudam.domain.share.enums.ShareKind;
import com.sudam.domain.share.enums.ShareSourceType;
import com.sudam.domain.share.exception.ShareException;
import com.sudam.domain.share.exception.code.ShareErrorCode;
import com.sudam.domain.share.service.ShareLinkFactory;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringSetting;
import com.sudam.domain.tutoring.repository.TutoringSettingRepository;
import com.sudam.domain.tutoring.service.GradeLabel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

// 오늘 근황(LESSON_UPDATE) · 다음 숙제(HOMEWORK): 기록한 회차만 보낼 수 있다.
// 숙제는 학생에게도 보낼 수 있다 (#167).
// 카카오 피드 템플릿은 링크가 필수라 받는 사람 링크 루트를 넣는다.
@Component
@RequiredArgsConstructor
public class SessionRecordShareMessageStrategy implements ShareMessageStrategy {

    // 보호자 동의가 필요한 학년 상한 (중2).
    private static final int GUARDIAN_CONSENT_MAX_GRADE = 8;
    private static final String LESSON_UPDATE_BUTTON = "근황 보기";
    private static final String HOMEWORK_BUTTON = "숙제 보기";

    private final SessionRecordRepository sessionRecordRepository;
    private final ShareRecipientFinder recipientFinder;
    private final ShareLinkFactory shareLinkFactory;
    private final TutoringSettingRepository tutoringSettingRepository;
    private final Clock clock;

    @Override
    public Set<ShareKind> kinds() {
        return Set.of(ShareKind.LESSON_UPDATE, ShareKind.HOMEWORK);
    }

    @Override
    public ShareDraft create(Long teacherId, CreateShareRequest request) {
        Long sessionId = request.sourceId();

        // 해당 회차id로 선생님 본인 과외의 회차 기록을 가져온다.
        SessionRecord record = sessionRecordRepository.findWithTutoringBySessionId(sessionId)
                .filter(found -> ShareRecipientFinder.isOwnedBy(found.getSession().getTutoring(), teacherId))
                .orElseThrow(() -> new ShareException(ShareErrorCode.SESSION_RECORD_NOT_FOUND));

        // 공유 목적이 HOMEWORK일 때, 다음 숙제가 없다면 예외를 반환한다.
        boolean homework = request.kind() == ShareKind.HOMEWORK;
        if (homework && !StringUtils.hasText(record.getNextHomework())) {
            throw new ShareException(ShareErrorCode.HOMEWORK_EMPTY);
        }

        Tutoring tutoring = record.getSession().getTutoring();
        // 숙제는 학생도 받을 수 있고, 근황은 학부모만 받는다.
        Participant recipient = recipientFinder.find(tutoring, request.participantId(),
                homework ? Set.of(ParticipantRole.PARENT, ParticipantRole.STUDENT) : Set.of(ParticipantRole.PARENT));
        if (homework && recipient.getRole() == ParticipantRole.STUDENT) {
            checkStudentHomework(tutoring, recipient);
        }

        return ShareDraft.builder()
                .recipient(recipient)
                .sourceType(ShareSourceType.SESSION)
                .sourceId(sessionId)
                .url(homework ? shareLinkFactory.homeworkUrl(recipient, sessionId)
                        : shareLinkFactory.lessonUpdateUrl(recipient.getLinkToken(), sessionId))
                .title(homework ? "다음 숙제" : tutoring.getStudentName() + " 학생 오늘 수업 근황")
                .description(homework
                        ? tutoring.getTeacher().getName() + " 선생님 · " + record.getNextHomework() + " 다음 수업 전까지 해오세요."
                        : lessonSummary(record))
                .buttonTitle(homework ? HOMEWORK_BUTTON : LESSON_UPDATE_BUTTON)
                .build();
    }

    // 학생 숙제는 학생 숙제 알림이 켜져 있어야 하고, 중2 이하(만 14세 미만)면 보호자 동의가 있어야 보낸다.
    private void checkStudentHomework(Tutoring tutoring, Participant student) {
        boolean notifyEnabled = tutoringSettingRepository.findById(tutoring.getId())
                .map(TutoringSetting::isHomeworkNotifyEnabled)
                .orElse(false);
        int grade = GradeLabel.currentLevel(tutoring.getGradeLevel(), tutoring.getGradeSchoolYear(), LocalDate.now(clock));
        boolean needsGuardianConsent = grade >= 1 && grade <= GUARDIAN_CONSENT_MAX_GRADE;
        if (!notifyEnabled || (needsGuardianConsent && student.getGuardianConsentAt() == null)) {
            throw new ShareException(ShareErrorCode.STUDENT_HOMEWORK_BLOCKED);
        }
    }

    // 예: "이해도 상 · 지난 숙제 완료 · 다음 숙제 수학익힘 32~35쪽 · 선생님 한 줄 "집중력이 좋았어요"". 값이 없는 부분은 뺀다.
    private static String lessonSummary(SessionRecord record) {
        List<String> parts = new ArrayList<>();
        parts.add("이해도 " + switch (record.getUnderstanding()) {
            case HIGH -> "상";
            case MEDIUM -> "중";
            case LOW -> "하";
        });
        if (record.getPreviousHomeworkResult() != null) {
            parts.add("지난 숙제 " + switch (record.getPreviousHomeworkResult()) {
                case DONE -> "완료";
                case PARTIAL -> "일부 완료";
                case NOT_DONE -> "안 함";
            });
        }
        if (StringUtils.hasText(record.getNextHomework())) {
            parts.add("다음 숙제 " + record.getNextHomework());
        }
        // 관찰 한 줄은 선생님이 쓴 문장 그대로 공개한다 (ERD 2.3.2 '선생님 한 줄').
        if (StringUtils.hasText(record.getObservationMemo())) {
            parts.add("선생님 한 줄 \"" + record.getObservationMemo() + "\"");
        }
        return String.join(SEPARATOR, parts);
    }
}
