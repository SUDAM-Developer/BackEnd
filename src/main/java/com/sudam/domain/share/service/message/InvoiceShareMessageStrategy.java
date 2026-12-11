package com.sudam.domain.share.service.message;

import com.sudam.domain.invoice.entity.Invoice;
import com.sudam.domain.invoice.enums.InvoiceKind;
import com.sudam.domain.invoice.enums.InvoiceStatus;
import com.sudam.domain.invoice.exception.InvoiceException;
import com.sudam.domain.invoice.exception.code.InvoiceErrorCode;
import com.sudam.domain.invoice.repository.InvoiceRepository;
import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.share.dto.request.CreateShareRequest;
import com.sudam.domain.share.enums.ShareKind;
import com.sudam.domain.share.enums.ShareSourceType;
import com.sudam.domain.share.exception.ShareException;
import com.sudam.domain.share.exception.code.ShareErrorCode;
import com.sudam.domain.share.service.ShareLinkFactory;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Set;

// 입금 안내 다시 보내기(PAYMENT_RESEND) · 첫 교육비 안내(FIRST_INVOICE): 아직 받을 돈이 남은 청구만 보낼 수 있다.
@Component
@RequiredArgsConstructor
public class InvoiceShareMessageStrategy implements ShareMessageStrategy {

    private static final String INVOICE_BUTTON = "교육비 보기";
    private static final String FIRST_INVOICE_BUTTON = "계좌 보기";

    private final InvoiceRepository invoiceRepository;
    private final ShareRecipientFinder recipientFinder;
    private final ShareLinkFactory shareLinkFactory;

    @Override
    public Set<ShareKind> kinds() {
        return Set.of(ShareKind.PAYMENT_RESEND, ShareKind.FIRST_INVOICE);
    }

    @Override
    public ShareDraft create(Long teacherId, CreateShareRequest request) {
        Invoice invoice = findPayableInvoice(teacherId, request.sourceId());
        return request.kind() == ShareKind.FIRST_INVOICE
                ? firstInvoice(invoice, request.participantId())
                : reminder(invoice, request.participantId());
    }

    // 입금 안내 다시 보내기
    private ShareDraft reminder(Invoice invoice, Long participantId) {
        Participant recipient = recipientFinder.find(invoice.getTutoring(), participantId);

        // 예: "다음 8회차 교육비 360,000원", 일부 입금이면 " · 남은 금액 240,000원"을 붙인다.
        String description = invoice.displayName() + " 교육비 " + ShareMessageStrategy.won(invoice.getAmount());
        if (invoice.paidAmount() > 0) {
            description += SEPARATOR + "남은 금액 " + ShareMessageStrategy.won(invoice.balance());
        }

        return ShareDraft.builder()
                .recipient(recipient)
                .sourceType(ShareSourceType.INVOICE)
                .sourceId(invoice.getId())
                .url(shareLinkFactory.invoiceUrl(recipient.getLinkToken(), invoice.getId()))
                .title(invoice.getTutoring().getStudentName() + " 학생 교육비 안내")
                .description(description)
                .buttonTitle(INVOICE_BUTTON)
                .build();
    }

    // 첫 교육비 안내: 과외를 만들 때 생긴 첫 청구(FIRST)만. 다음 청구는 입금 안내 다시 보내기(PAYMENT_RESEND)로 보낸다.
    private ShareDraft firstInvoice(Invoice invoice, Long participantId) {
        if (invoice.getKind() != InvoiceKind.FIRST) {
            throw new ShareException(ShareErrorCode.NOT_FIRST_INVOICE);
        }
        Participant recipient = recipientFinder.find(invoice.getTutoring(), participantId);

        // 예: "윤서아 학생 첫 8회차 교육비 360,000원 · 입금 계좌" (Figma S19 카톡 카드)
        return ShareDraft.builder()
                .recipient(recipient)
                .sourceType(ShareSourceType.INVOICE)
                .sourceId(invoice.getId())
                .url(shareLinkFactory.invoiceUrl(recipient.getLinkToken(), invoice.getId()))
                .title("첫 교육비 안내")
                .description(invoice.getTutoring().getStudentName() + " 학생 " + invoice.displayName()
                        + " 교육비 " + ShareMessageStrategy.won(invoice.getAmount()) + SEPARATOR + "입금 계좌")
                .buttonTitle(FIRST_INVOICE_BUTTON)
                .build();
    }

    // 선생님 본인 과외의 청구이고 아직 받을 돈이 남았는지(취소 · 완납이 아님) 확인한다.
    private Invoice findPayableInvoice(Long teacherId, Long invoiceId) {
        Invoice invoice = invoiceRepository.findById(invoiceId)
                .filter(found -> ShareRecipientFinder.isOwnedBy(found.getTutoring(), teacherId))
                .orElseThrow(() -> new InvoiceException(InvoiceErrorCode.INVOICE_NOT_FOUND));
        if (invoice.getStatus() == InvoiceStatus.CANCELED) {
            throw new InvoiceException(InvoiceErrorCode.INVOICE_CANCELED);
        }
        if (invoice.getStatus() == InvoiceStatus.PAID) {
            throw new InvoiceException(InvoiceErrorCode.ALREADY_PAID);
        }
        return invoice;
    }
}
