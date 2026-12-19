package com.sudam.domain.payment.service;

import com.sudam.domain.consult.exception.ConsultException;
import com.sudam.domain.consult.exception.code.ConsultErrorCode;
import com.sudam.domain.consult.repository.ConsultStudentRepository;
import com.sudam.domain.payment.config.PaymentProperties;
import com.sudam.domain.payment.dto.response.CheckoutResponse;
import com.sudam.domain.payment.dto.response.PaymentRequestResponse;
import com.sudam.domain.payment.entity.PaymentRequest;
import com.sudam.domain.payment.enums.PaymentProduct;
import com.sudam.domain.payment.enums.PaymentRequestStatus;
import com.sudam.domain.payment.exception.PaymentException;
import com.sudam.domain.payment.exception.code.PaymentErrorCode;
import com.sudam.domain.payment.repository.PaymentRequestRepository;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.exception.UserException;
import com.sudam.domain.user.exception.code.UserErrorCode;
import com.sudam.domain.user.repository.TeacherProfileRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 선생님 쪽 결제: 결제 안내(T-31 · T-33), [입금했어요], 입금 확인(T-32), 입금 내역(1.2.5).
 * [입금했어요]는 승인 대기 요청만 만들고 아무것도 열지 않는다. 여는 일은 관리자 승인({@link AdminPaymentService})이 한다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PaymentRequestService {

    private final PaymentRequestRepository paymentRequestRepository;
    private final TeacherProfileRepository teacherProfileRepository;
    private final PaymentProperties paymentProperties;
    private final Clock clock;
    private final ConsultStudentRepository consultStudentRepository;

    /***
     * 함수 기능: 결제 화면에 보여 줄 금액 · 입금 계좌 · 입금자명을 돌려준다.
     *          같은 상품이 이미 승인 대기면 그 요청 ID를 함께 줘서 프론트가 입금 확인 화면으로 바로 가게 한다 (11.5.1 진입).
     * @param teacherId 로그인한 선생님 (= users.id)
     * @param product 결제할 상품
     */
    public CheckoutResponse checkout(Long teacherId, PaymentProduct product) {
        TeacherProfile profile = findProfile(teacherId);
        PaymentProperties.DepositAccount account = paymentProperties.account();

        // 이용권 결제에서 소개서를 아직 안 열었으면 '소개서 전문도 함께 받기' 카드에 묶음 가격을 보여 준다.
        Integer bundleUpgradeAmount = product == PaymentProduct.CURRICULUM_PASS && !profile.isIntroUnlocked()
                ? paymentProperties.priceOf(PaymentProduct.BUNDLE)
                : null;
        Long pendingRequestId = findPending(teacherId, product).map(PaymentRequest::getId).orElse(null);

        return new CheckoutResponse(
                product,
                product.getDisplayName(),
                paymentProperties.priceOf(product),
                profile.getName(),
                new CheckoutResponse.Account(account.bankName(), account.accountNumber(), account.accountHolder()),
                profile.isIntroUnlocked(),
                bundleUpgradeAmount,
                pendingRequestId);
    }

    /***
     * 함수 기능: [입금했어요]. 승인 대기 결제 요청을 만든다 (금액 · 입금자명은 지금 값의 스냅샷).
     *          같은 상품이 이미 승인 대기면 새로 만들지 않고 그 요청을 돌려준다 (11.5.1 '두 번 누름').
     *          프로필 행을 잠가 같은 선생님의 동시 요청을 한 줄로 세운다. DB 유일 제약(teacher_id, pending_key)이 마지막 방어선이다.
     * @param teacherId 로그인한 선생님 (= users.id)
     * @param product 상품
     * @return 요청과 새로 만들었는지 여부
     */
    @Transactional
    public PaymentRequestResult request(Long teacherId, PaymentProduct product) {
        return request(teacherId, product, null);
    }

    /***
     * 함수 기능: [입금했어요]에 과외 임시 저장을 연결한다 (구독 시트 T-33). 새로 만든 요청에만 연결한다.
     * @param tutoringDraftId 방금 저장한 저장본 ID (없으면 null)
     */
    @Transactional
    public PaymentRequestResult request(Long teacherId, PaymentProduct product, Long tutoringDraftId) {
        return request(teacherId, product, tutoringDraftId, null);
    }

    /***
     * 함수 기능: [입금했어요]에 상담 학생을 연결한다 ([커리큘럼 초안 받기]에서 온 결제, 11.3.1 · 11.5.2).
     *          이용권이 생기는 상품(묶음 · 커리큘럼 이용권)일 때만 연결하고 구독이면 무시한다. 새로 만든 요청에만 연결한다.
     * @param consultStudentId 내 상담 학생 (없으면 null)
     * @throws ConsultException 없거나 내 상담 학생이 아님 (CONSULT404_1)
     */
    @Transactional
    public PaymentRequestResult request(Long teacherId, PaymentProduct product, Long tutoringDraftId,
                                        Long consultStudentId) {
        Long linkedConsultStudentId = product == PaymentProduct.SUBSCRIPTION ? null : consultStudentId;
        if (linkedConsultStudentId != null) {
            consultStudentRepository.findById(linkedConsultStudentId)
                    .filter(found -> !found.isDeleted() && found.isOwnedBy(teacherId))
                    .orElseThrow(() -> new ConsultException(ConsultErrorCode.CONSULT_STUDENT_NOT_FOUND));
        }

        // 1. 프로필 잠금: 없으면 USER404_2.
        TeacherProfile profile = teacherProfileRepository.findByIdForUpdate(teacherId)
                .orElseThrow(() -> new UserException(UserErrorCode.PROFILE_NOT_FOUND));

        // 2. 같은 상품 승인 대기가 있으면 그대로 돌려준다.
        Optional<PaymentRequest> pending = findPending(teacherId, product);
        if (pending.isPresent()) {
            return new PaymentRequestResult(PaymentRequestResponse.from(pending.get()), false);
        }

        // 3. 소개서 단품은 팔지 않는다. 이미 열렸으면 묶음을 다시 살 수 없다 (이용권으로 결제).
        if (product == PaymentProduct.BUNDLE && profile.isIntroUnlocked()) {
            throw new PaymentException(PaymentErrorCode.INTRO_ALREADY_UNLOCKED);
        }

        // 4. 저장.
        PaymentRequest created = PaymentRequest.request(
                profile, product, paymentProperties.priceOf(product), profile.getName(), LocalDateTime.now(clock));
        created.linkTutoringDraft(tutoringDraftId);
        created.linkConsultStudent(linkedConsultStudentId);
        PaymentRequest saved = paymentRequestRepository.save(created);
        log.info("[결제 요청] paymentRequestId={}, product={}", saved.getId(), product);
        return new PaymentRequestResult(PaymentRequestResponse.from(saved), true);
    }

    /***
     * 함수 기능: 입금 확인 화면(T-32)의 요청 한 건. 다른 선생님의 요청이면 없는 것과 같이 PAYMENT404_1.
     */
    public PaymentRequestResponse get(Long teacherId, Long paymentRequestId) {
        return paymentRequestRepository.findById(paymentRequestId)
                .filter(request -> request.getTeacher().getId().equals(teacherId))
                .map(PaymentRequestResponse::from)
                .orElseThrow(() -> new PaymentException(PaymentErrorCode.PAYMENT_REQUEST_NOT_FOUND));
    }

    /***
     * 함수 기능: 설정 '입금 내역'(1.2.5). 내 결제 요청 전부를 최신순으로.
     */
    public List<PaymentRequestResponse> list(Long teacherId) {
        return paymentRequestRepository.findByTeacherIdOrderByRequestedAtDescIdDesc(teacherId).stream()
                .map(PaymentRequestResponse::from)
                .toList();
    }

    private Optional<PaymentRequest> findPending(Long teacherId, PaymentProduct product) {
        return paymentRequestRepository.findByTeacherIdAndProductAndStatus(
                teacherId, product, PaymentRequestStatus.PENDING);
    }

    private TeacherProfile findProfile(Long teacherId) {
        return teacherProfileRepository.findById(teacherId)
                .orElseThrow(() -> new UserException(UserErrorCode.PROFILE_NOT_FOUND));
    }
}
