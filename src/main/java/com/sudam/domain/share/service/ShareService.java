package com.sudam.domain.share.service;

import com.sudam.domain.invoice.entity.Invoice;
import com.sudam.domain.invoice.enums.InvoiceKind;
import com.sudam.domain.invoice.enums.InvoiceStatus;
import com.sudam.domain.invoice.exception.InvoiceException;
import com.sudam.domain.invoice.exception.code.InvoiceErrorCode;
import com.sudam.domain.invoice.repository.InvoiceRepository;
import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.NotificationConsent;
import com.sudam.domain.participant.enums.ParticipantRole;
import com.sudam.domain.participant.enums.ReceiveMethod;
import com.sudam.domain.participant.repository.ParticipantRepository;
import com.sudam.domain.record.entity.SessionRecord;
import com.sudam.domain.record.repository.SessionRecordRepository;
import com.sudam.domain.report.entity.SettlementReport;
import com.sudam.domain.report.exception.ReportException;
import com.sudam.domain.report.exception.code.ReportErrorCode;
import com.sudam.domain.report.repository.SettlementReportRepository;
import com.sudam.domain.share.dto.request.CreateShareRequest;
import com.sudam.domain.share.dto.response.ShareResponse;
import com.sudam.domain.share.entity.LinkShare;
import com.sudam.domain.share.enums.ShareKind;
import com.sudam.domain.share.enums.ShareSourceType;
import com.sudam.domain.share.exception.ShareException;
import com.sudam.domain.share.exception.code.ShareErrorCode;
import com.sudam.domain.share.repository.LinkShareRepository;
import com.sudam.domain.tutoring.entity.Tutoring;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 카카오톡 공유 정보를 만든다. 선생님이 공유 창을 열기 직전에 불러 메시지(링크 · 제목 · 설명 · 버튼)를 받고,
 * 공유 기록(link_shares)을 REQUESTED로 남긴다. 보낸 것은 원인 데이터의 확인 API가 SENT로 바꾼다 (LinkShareRecorder).
 * 지금은 정산 리포트(SETTLEMENT_REPORT), 입금 안내 다시 보내기(PAYMENT_RESEND), 오늘 근황(LESSON_UPDATE), 다음 숙제(HOMEWORK),
 * 과외 초대(INVITE) · 초대 다시(INVITE_RESEND), 첫 교육비 안내(FIRST_INVOICE)만 지원한다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ShareService {

    private static final String REPORT_BUTTON = "링크로 보기";
    private static final String INVOICE_BUTTON = "교육비 보기";
    private static final String INVITE_BUTTON = "수업계획서 보기";
    private static final String FIRST_INVOICE_BUTTON = "계좌 보기";
    private static final String SEPARATOR = " · ";

    private final SettlementReportRepository settlementReportRepository;
    private final InvoiceRepository invoiceRepository;
    private final SessionRecordRepository sessionRecordRepository;
    private final ParticipantRepository participantRepository;
    private final LinkShareRepository linkShareRepository;
    private final ShareLinkFactory shareLinkFactory;
    private final Clock clock;

    /***
     * 함수 기능: 공유 종류에 맞는 메시지를 만들고 공유 기록을 REQUESTED로 남긴다.
     * @param teacherId 로그인한 선생님 (users.id)
     * @param request   종류 · 원인 ID · 받는 사람
     * @return 공유 기록 ID와 카카오톡 메시지
     */
    @Transactional
    public ShareResponse create(Long teacherId, CreateShareRequest request) {

        // 초대 계열은 원인 데이터가 없어 sourceId를 받지 않는다 (보내도 무시).
        if (request.kind() == ShareKind.INVITE || request.kind() == ShareKind.INVITE_RESEND) {
            return shareInvite(teacherId, request.kind(), request.participantId());
        }
        // 나머지 종류는 sourceId가 있어야 한다.
        if (request.sourceId() == null) {
            throw new ShareException(ShareErrorCode.SOURCE_ID_REQUIRED);
        }
        return switch (request.kind()) {
            case SETTLEMENT_REPORT -> shareReport(teacherId, request.sourceId(), request.participantId());
            case PAYMENT_RESEND -> shareInvoiceReminder(teacherId, request.sourceId(), request.participantId());
            case FIRST_INVOICE -> shareFirstInvoice(teacherId, request.sourceId(), request.participantId());
            case LESSON_UPDATE, HOMEWORK ->
                    shareSessionRecord(teacherId, request.kind(), request.sourceId(), request.participantId());
            default -> throw new ShareException(ShareErrorCode.UNSUPPORTED_KIND);
        };
    }

    // 정산 리포트: 코멘트를 확인한 리포트만 보낼 수 있다 (발송 확인과 같은 규칙). 이미 보낸 리포트도 다시 공유할 수 있다.
    private ShareResponse shareReport(Long teacherId, Long reportId, Long participantId) {
        SettlementReport report = settlementReportRepository.findWithTutoringById(reportId)
                .filter(found -> isOwnedBy(found.getTutoring(), teacherId))
                .orElseThrow(() -> new ReportException(ReportErrorCode.REPORT_NOT_FOUND));

        // 코멘트를 확인하지 않았다면 예외 발생
        if (!report.isCommentReviewed()) {
            throw new ReportException(ReportErrorCode.COMMENT_NOT_REVIEWED);
        }

        // 보낼 대상을 찾는다.
        Participant recipient = findRecipient(report.getTutoring(), participantId);

        // 예: "수업 8/8회 · 숙제 수행률 88% · 다음 8회차 교육비 360,000원". 숙제 결과 · 함께 보낸 청구가 없으면 그 부분은 뺀다.
        List<String> parts = new ArrayList<>();
        parts.add("수업 " + report.getCompletedCount() + "/" + report.getTargetCount() + "회");
        if (report.getHomeworkRate() != null) {
            parts.add("숙제 수행률 " + report.getHomeworkRate() + "%");
        }
        invoiceRepository.findActiveByReportIdAndTeacherId(reportId, teacherId)
                .ifPresent(invoice -> parts.add(invoice.displayName() + " 교육비 " + won(invoice.getAmount())));

        LinkShare share = request(recipient, ShareKind.SETTLEMENT_REPORT, ShareSourceType.REPORT, reportId);

        return ShareResponse.builder()
                .shareId(share.getId())
                .url(shareLinkFactory.reportUrl(recipient.getLinkToken(), reportId))
                .title(report.getTutoring().getStudentName() + " 학생 " + report.getTargetCount() + "회차 정산 리포트")
                .description(String.join(SEPARATOR, parts))
                .buttonTitle(REPORT_BUTTON)
                .build();
    }

    // 입금 안내 다시 보내기: 아직 다 받지 않은 청구만.
    private ShareResponse shareInvoiceReminder(Long teacherId, Long invoiceId, Long participantId) {
        Invoice invoice = findPayableInvoice(teacherId, invoiceId);
        Participant recipient = findRecipient(invoice.getTutoring(), participantId);

        // 예: "다음 8회차 교육비 360,000원", 일부 입금이면 " · 남은 금액 240,000원"을 붙인다.
        String description = invoice.displayName() + " 교육비 " + won(invoice.getAmount());
        if (invoice.paidAmount() > 0) {
            description += SEPARATOR + "남은 금액 " + won(invoice.balance());
        }

        LinkShare share = request(recipient, ShareKind.PAYMENT_RESEND, ShareSourceType.INVOICE, invoiceId);

        return ShareResponse.builder()
                .shareId(share.getId())
                .url(shareLinkFactory.invoiceUrl(recipient.getLinkToken(), invoiceId))
                .title(invoice.getTutoring().getStudentName() + " 학생 교육비 안내")
                .description(description)
                .buttonTitle(INVOICE_BUTTON)
                .build();
    }

    // 첫 교육비 안내: 과외를 만들 때 생긴 첫 청구(FIRST)만. 다음 청구는 입금 안내 다시 보내기(PAYMENT_RESEND)로 보낸다.
    private ShareResponse shareFirstInvoice(Long teacherId, Long invoiceId, Long participantId) {
        Invoice invoice = findPayableInvoice(teacherId, invoiceId);
        if (invoice.getKind() != InvoiceKind.FIRST) {
            throw new ShareException(ShareErrorCode.NOT_FIRST_INVOICE);
        }
        Participant recipient = findRecipient(invoice.getTutoring(), participantId);

        LinkShare share = request(recipient, ShareKind.FIRST_INVOICE, ShareSourceType.INVOICE, invoiceId);

        // 예: "윤서아 학생 첫 8회차 교육비 360,000원 · 입금 계좌" (Figma S19 카톡 카드)
        return ShareResponse.builder()
                .shareId(share.getId())
                .url(shareLinkFactory.invoiceUrl(recipient.getLinkToken(), invoiceId))
                .title("첫 교육비 안내")
                .description(invoice.getTutoring().getStudentName() + " 학생 " + invoice.displayName()
                        + " 교육비 " + won(invoice.getAmount()) + SEPARATOR + "입금 계좌")
                .buttonTitle(FIRST_INVOICE_BUTTON)
                .build();
    }

    // 과외 초대 · 초대 다시: 링크 루트(L-07 수업 계획서 · 과외 안내)로 보낸다.
    private ShareResponse shareInvite(Long teacherId, ShareKind kind, Long participantId) {
        // 원인 데이터가 없으므로 받는 사람의 과외로 선생님 본인 과외인지 확인한다. 남의 과외 참여자도 '없음'으로 응답한다.
        Tutoring tutoring = participantRepository.findById(participantId)
                .map(Participant::getTutoring)
                .filter(found -> isOwnedBy(found, teacherId))
                .orElseThrow(() -> new ShareException(ShareErrorCode.RECIPIENT_NOT_FOUND));
        Participant recipient = findRecipient(tutoring, participantId);

        LinkShare share = request(recipient, kind, null, null);

        return ShareResponse.builder()
                .shareId(share.getId())
                .url(shareLinkFactory.rootUrl(recipient.getLinkToken()))
                .title("과외 초대")
                .description(tutoring.getTeacher().getName() + " 선생님이 " + tutoring.getStudentName()
                        + " 학생 과외에 초대했습니다. 첫 수업 전에 수업 계획서를 확인해주세요. 회차, 근황, 일정, 교육비를 여기서 확인하세요.")
                .buttonTitle(INVITE_BUTTON)
                .build();
    }

    // 선생님 본인 과외의 청구이고 아직 받을 돈이 남았는지(취소 · 완납이 아님) 확인한다.
    private Invoice findPayableInvoice(Long teacherId, Long invoiceId) {
        Invoice invoice = invoiceRepository.findById(invoiceId)
                .filter(found -> isOwnedBy(found.getTutoring(), teacherId))
                .orElseThrow(() -> new InvoiceException(InvoiceErrorCode.INVOICE_NOT_FOUND));
        if (invoice.getStatus() == InvoiceStatus.CANCELED) {
            throw new InvoiceException(InvoiceErrorCode.INVOICE_CANCELED);
        }
        if (invoice.getStatus() == InvoiceStatus.PAID) {
            throw new InvoiceException(InvoiceErrorCode.ALREADY_PAID);
        }
        return invoice;
    }

    // 오늘 근황 · 다음 숙제: 기록한 회차만 보낼 수 있다. 메시지만으로 다 보여 주므로 따로 화면이 없고 버튼도 없다.
    // 카카오 피드 템플릿은 링크가 필수라 받는 사람 링크 루트를 넣는다.
    private ShareResponse shareSessionRecord(Long teacherId, ShareKind kind, Long sessionId, Long participantId) {

        // 해당 회차id로 선생님 본인 과외의 회차 기록을 가져온다.
        SessionRecord record = sessionRecordRepository.findWithTutoringBySessionId(sessionId)
                .filter(found -> isOwnedBy(found.getSession().getTutoring(), teacherId))
                .orElseThrow(() -> new ShareException(ShareErrorCode.SESSION_RECORD_NOT_FOUND));

        // 공유 목적이 HOMEWORK일 때, 다음 숙제가 없다면 예외를 반환한다.
        boolean homework = kind == ShareKind.HOMEWORK;
        if (homework && !StringUtils.hasText(record.getNextHomework())) {
            throw new ShareException(ShareErrorCode.HOMEWORK_EMPTY);
        }

        Tutoring tutoring = record.getSession().getTutoring();
        Participant recipient = findRecipient(tutoring, participantId);

        LinkShare share = request(recipient, kind, ShareSourceType.SESSION, sessionId);

        return ShareResponse.builder()
                .shareId(share.getId())
                .url(shareLinkFactory.rootUrl(recipient.getLinkToken()))
                .title(tutoring.getStudentName() + (homework ? " 학생 다음 숙제" : " 학생 오늘 수업 근황"))
                .description(homework ? record.getNextHomework() : lessonSummary(record))
                .build();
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

    // 받는 사람: 그 과외의 삭제되지 않은 학부모이고 링크 토큰이 있어야 한다. 남의 과외 참여자도 '없음'으로 응답한다.
    private Participant findRecipient(Tutoring tutoring, Long participantId) {

        Participant recipient = participantRepository.findById(participantId)
                .filter(found -> Objects.equals(found.getTutoring().getId(), tutoring.getId()))
                .filter(found -> found.getRemovedAt() == null)
                .filter(found -> found.getRole() == ParticipantRole.PARENT)
                .filter(found -> found.getLinkToken() != null)
                .orElseThrow(() -> new ShareException(ShareErrorCode.RECIPIENT_NOT_FOUND));

        // 받지 않기로 했거나 첫 입장에서 수신을 거부한 사람에게는 보내지 않는다 (초대 수락 대기는 보낼 수 있다).
        if (recipient.getReceiveMethod() == ReceiveMethod.NONE
                || recipient.getNotificationConsent() == NotificationConsent.REJECTED) {
            throw new ShareException(ShareErrorCode.RECIPIENT_REJECTED);
        }

        return recipient;
    }

    // 선생님이 '링크 복사' 버튼을 여러번 클릭 -> 같은 LinkShare가 여러번 생성 -> '안 보낸 카톡'에 같은 근황이 3건이 뜨게된다.
    // 이러한 상황을 막기 위해, 새 REQUESTED를 만들 때 같은 조건의 이전 REQUESTED는 DISMISSED로 바꿔 최신 1건만 남긴다.
    private LinkShare request(Participant recipient, ShareKind kind, ShareSourceType sourceType, Long sourceId) {
        linkShareRepository.dismissRequested(kind, sourceType, sourceId, recipient.getId());
        return linkShareRepository.save(LinkShare.request(recipient, kind, sourceType, sourceId,
                LocalDateTime.now(clock)));
    }

    // 선생님 본인 과외이고 삭제되지 않은 과외인지 확인한다.
    private static boolean isOwnedBy(Tutoring tutoring, Long teacherId) {
        return Objects.equals(tutoring.getTeacher().getId(), teacherId) && !tutoring.isDeleted();
    }

    private static String won(int amount) {
        return String.format("%,d원", amount);
    }
}
