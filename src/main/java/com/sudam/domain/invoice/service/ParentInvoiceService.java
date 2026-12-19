package com.sudam.domain.invoice.service;

import com.sudam.domain.invoice.dto.response.ParentInvoiceResponse;
import com.sudam.domain.invoice.entity.Invoice;
import com.sudam.domain.invoice.enums.InvoiceStatus;
import com.sudam.domain.invoice.exception.InvoiceException;
import com.sudam.domain.invoice.exception.code.InvoiceErrorCode;
import com.sudam.domain.invoice.repository.InvoiceRepository;
import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.exception.ParticipantException;
import com.sudam.domain.participant.service.ParticipantLinkService;
import com.sudam.domain.push.service.PushNotificationService;
import com.sudam.domain.report.enums.ReportStatus;
import com.sudam.domain.report.repository.SettlementReportRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * 학부모가 카카오톡 교육비 링크(/l/{token}/invoices/{id})로 교육비를 보고 [입금했어요]를 누른다.
 * 로그인 대신 참여자 링크 토큰으로 본인을 확인한다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ParentInvoiceService {

    private final ParticipantLinkService participantLinkService;
    private final InvoiceRepository invoiceRepository;
    private final SettlementReportRepository settlementReportRepository;
    private final PreviousUnpaidAmountReader previousUnpaidAmountReader;
    private final PushNotificationService pushNotificationService;
    private final Clock clock;

    /***
     * 함수 기능: 링크 토큰의 학부모가 자기 과외의 교육비 안내를 연다.
     *          링크를 처음 연 것이면 초대 수락으로 처리한다 (첫 교육비 링크로 먼저 들어온 경우).
     * @param linkToken 학부모 링크 토큰
     * @param invoiceId 청구 ID
     * @return 교육비 · 정산 단위 · 입금 계좌(전체 번호) · 입금 상태
     * @throws ParticipantException 링크가 없거나 만료 · 폐기됐거나 학부모가 아니면 PARTICIPANT404_1
     * @throws InvoiceException     청구가 없거나, 링크의 과외 청구가 아니거나, 취소됐으면 INVOICE404_1
     */
    @Transactional
    public ParentInvoiceResponse get(String linkToken, Long invoiceId) {
        Participant parent = participantLinkService.resolveParent(linkToken);
        participantLinkService.acceptInvite(parent);
        Invoice invoice = findOwn(invoiceRepository.findById(invoiceId), parent);
        return toResponse(invoice, parent);
    }

    /***
     * 함수 기능: 학부모가 [입금했어요]를 눌러 선생님에게 입금 확인을 요청한다.
     *          청구 행을 잠그고 바꾸므로 두 학부모가 동시에 눌러도 먼저 누른 한 명만 남는다.
     *          조회가 아닌 행동이라 초대 수락은 하지 않는다 (링크를 열 때 이미 처리됨).
     * @param linkToken 학부모 링크 토큰
     * @param invoiceId 청구 ID
     * @return 요청 후 교육비 카드 (상태 CONFIRM_REQUESTED)
     * @throws ParticipantException 링크가 올바르지 않으면 PARTICIPANT404_1
     * @throws InvoiceException     링크의 과외 청구가 아니거나 취소됐으면 INVOICE404_1,
     *                              입금 대기 · 일부 입금이 아니면 INVOICE409_5
     */
    @Transactional
    public ParentInvoiceResponse requestConfirm(String linkToken, Long invoiceId) {
        Participant parent = participantLinkService.resolveParent(linkToken);
        Invoice invoice = findOwn(invoiceRepository.findByIdForUpdate(invoiceId), parent);
        invoice.requestConfirm(parent, LocalDateTime.now(clock));
        // 요청할 수 없는 상태면 위에서 INVOICE409_5가 나므로 여기까지 오면 상태가 바뀐 것이다.
        pushNotificationService.paymentConfirmRequested(parent.getTutoring().getTeacher().getId(),
                parent.getTutoring().getStudentName());
        // 학부모는 로그인하지 않아 MDC에 userId가 없으므로 참여자 ID를 남긴다. 링크 토큰은 비밀값이라 남기지 않는다.
        log.info("[학부모 입금 확인 요청] invoiceId={}, participantId={}", invoiceId, parent.getId());
        return toResponse(invoice, parent);
    }

    // 교육비 아래 '지난 미납 잔액' 별도 줄(L-04 ⑤)을 함께 채운다.
    private ParentInvoiceResponse toResponse(Invoice invoice, Participant parent) {
        return ParentInvoiceResponse.of(invoice, parent.getTutoring(), previousUnpaidAmountReader.read(invoice));
    }

    // 링크의 과외 청구만 연다. 다른 과외 청구 · 취소된 청구 · 보내기 전 리포트의 청구도 '없음'으로 응답한다.
    private Invoice findOwn(Optional<Invoice> found, Participant parent) {
        return found
                .filter(invoice -> invoice.getTutoring().getId().equals(parent.getTutoring().getId()))
                .filter(invoice -> invoice.getStatus() != InvoiceStatus.CANCELED)
                .filter(this::isReportSentOrAbsent)
                .orElseThrow(() -> new InvoiceException(InvoiceErrorCode.INVOICE_NOT_FOUND));
    }

    // 정산 리포트와 함께 보낼 청구는 선생님이 리포트를 보낸 뒤에만 학부모에게 보인다 (보내기 전에는 금액을 고칠 수 있다).
    // 리포트 없이 만든 청구(선불 첫 청구 등)는 바로 보인다. 학부모 리포트 링크의 '보낸 리포트만' 규칙과 같다.
    private boolean isReportSentOrAbsent(Invoice invoice) {
        return invoice.getReportId() == null
                || settlementReportRepository.existsByIdAndStatus(invoice.getReportId(), ReportStatus.SENT);
    }
}
