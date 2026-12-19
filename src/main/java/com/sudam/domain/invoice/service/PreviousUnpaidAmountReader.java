package com.sudam.domain.invoice.service;

import com.sudam.domain.invoice.entity.Invoice;
import com.sudam.domain.invoice.repository.InvoiceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Objects;

/**
 * 지난 미납 잔액 (6.1.2 '이번 금액과 합산하지 않고 별도 줄로 표시').
 * 입금 현황 목록 · 정산 리포트 교육비 · 학부모 교육비가 같은 계산을 쓰도록 한 곳에 둔다 (docs/api/README.md '금액 이름').
 */
@Component
@RequiredArgsConstructor
public class PreviousUnpaidAmountReader {

    private final InvoiceRepository invoiceRepository;

    /***
     * 함수 기능: 청구 하나의 지난 미납 잔액을 읽는다. 같은 과외의 잔액이 남을 수 있는 청구를 한 번 조회한다.
     *          트랜잭션 안에서 호출한다.
     * @param invoice 기준 청구
     * @return 같은 과외에서 이 청구보다 먼저 만든 취소 안 된 청구들의 잔액 합. 없으면 0
     */
    public int read(Invoice invoice) {
        Collection<Invoice> unsettled = invoiceRepository.findAllByTutoringIdAndStatusIn(
                invoice.getTutoring().getId(), InvoiceService.UNSETTLED_STATUSES);
        return sum(invoice, unsettled);
    }

    /***
     * 함수 기능: 이미 읽어 둔 청구 목록에서 지난 미납 잔액을 더한다. 목록에 다른 과외 청구가 섞여 있어도 된다.
     *          먼저 만든 청구는 ID가 작다. 잔액이 남을 수 있는 청구(PENDING · PARTIAL · CONFIRM_REQUESTED)는
     *          모두 unsettled에 있어야 한다. 완납 · 취소 청구는 잔액이 없으므로 빠져도 결과가 같다.
     * @param invoice   기준 청구
     * @param unsettled 잔액이 남을 수 있는 청구들
     * @return 지난 미납 잔액 (0 이상)
     */
    static int sum(Invoice invoice, Collection<Invoice> unsettled) {
        Long tutoringId = invoice.getTutoring().getId();
        return unsettled.stream()
                .filter(other -> Objects.equals(other.getTutoring().getId(), tutoringId))
                .filter(other -> other.getId() < invoice.getId())
                .mapToInt(other -> Math.max(0, other.balance()))
                .sum();
    }
}
