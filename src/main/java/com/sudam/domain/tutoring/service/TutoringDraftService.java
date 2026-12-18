package com.sudam.domain.tutoring.service;

import com.sudam.domain.payment.entity.PaymentRequest;
import com.sudam.domain.payment.enums.PaymentProduct;
import com.sudam.domain.payment.enums.PaymentRequestStatus;
import com.sudam.domain.payment.enums.SubscriptionAccess;
import com.sudam.domain.payment.service.PaymentRequestResult;
import com.sudam.domain.payment.service.PaymentRequestService;
import com.sudam.domain.payment.service.SubscriptionAccessReader;
import com.sudam.domain.tutoring.dto.request.TutoringCreateRequest;
import com.sudam.domain.tutoring.dto.response.TutoringDraftResponse;
import com.sudam.domain.tutoring.dto.response.TutoringDraftSaveResponse;
import com.sudam.domain.tutoring.entity.TutoringDraft;
import com.sudam.domain.tutoring.enums.TutoringDraftCardStatus;
import com.sudam.domain.tutoring.enums.TutoringDraftStatus;
import com.sudam.domain.tutoring.enums.TutoringStatus;
import com.sudam.domain.tutoring.exception.TutoringException;
import com.sudam.domain.tutoring.exception.code.TutoringErrorCode;
import com.sudam.domain.tutoring.repository.TutoringDraftRepository;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.repository.TeacherProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * 과외 임시 저장 (1.2.2 · 7.1.1). 두 번째 학생 구독 시트(T-33)의 [입금했어요]가 입력한 과외를 저장하고 구독 결제 요청을 만든다.
 * 구독이 승인되면 학생 탭 카드의 [이어서 만들기]가 저장한 값에 draftId를 붙여 POST /tutorings를 부른다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TutoringDraftService {

    private final TutoringDraftRepository draftRepository;
    private final TutoringRepository tutoringRepository;
    private final TeacherProfileRepository teacherProfileRepository;
    private final TutoringCreateService tutoringCreateService;
    private final SubscriptionAccessReader subscriptionAccessReader;
    private final PaymentRequestService paymentRequestService;

    /***
     * 함수 기능: 입력한 과외를 저장(선생님당 1건, 다시 저장하면 덮어씀)하고 구독 결제 요청(승인 대기)을 만든다.
     *          과외 만들기와 같은 검증을 하고, 구독이 실제로 필요할 때만 받는다.
     * @param teacherId 로그인한 선생님 (= users.id)
     * @param request POST /tutorings와 같은 본문 (draftId 없이)
     * @throws TutoringException 검증 실패(400) · 구독 승인 대기(402_2) · 프로필 없음(404_1) · 구독이 필요 없음(409_1)
     */
    @Transactional
    public TutoringDraftSaveResponse save(Long teacherId, TutoringCreateRequest request) {
        // 1. 검증: 저장본에서 다시 저장본을 가리킬 수 없다. 나머지는 과외 만들기와 같다.
        if (request.draftId() != null) {
            throw new TutoringException(TutoringErrorCode.UNSUPPORTED_FIELD);
        }
        tutoringCreateService.validate(request);

        // 2. 프로필 잠금: 과외 만들기 · [입금했어요]와 같은 순서(프로필 먼저)로 한 줄로 세운다.
        TeacherProfile teacher = teacherProfileRepository.findByIdForUpdate(teacherId)
                .orElseThrow(() -> new TutoringException(TutoringErrorCode.TEACHER_PROFILE_NOT_FOUND));

        // 3. 구독이 필요한 상황인지: 승인 대기면 402_2(토스트), 수업 중 과외가 없거나 구독 이용 중이면 409_1.
        SubscriptionAccess access = subscriptionAccessReader.check(teacherId);
        if (access == SubscriptionAccess.PENDING) {
            throw new TutoringException(TutoringErrorCode.SUBSCRIPTION_PENDING);
        }
        long activeCount = tutoringRepository.countByTeacherIdAndStatusAndDeletedAtIsNull(teacherId,
                TutoringStatus.ACTIVE);
        if (activeCount == 0 || access == SubscriptionAccess.USABLE) {
            throw new TutoringException(TutoringErrorCode.DRAFT_NOT_NEEDED);
        }

        // 4. 저장본 덮어쓰기 또는 새로 저장.
        TutoringDraft draft = draftRepository.findByTeacherIdAndStatus(teacherId, TutoringDraftStatus.SAVED)
                .map(found -> {
                    found.overwrite(request);
                    return found;
                })
                .orElseGet(() -> draftRepository.save(TutoringDraft.save(teacher, request)));

        // 5. 구독 결제 요청 (승인 대기, 저장본 연결).
        PaymentRequestResult result = paymentRequestService.request(teacherId, PaymentProduct.SUBSCRIPTION,
                draft.getId());
        return new TutoringDraftSaveResponse(draft.getId(), draft.getStudentName(), result.response());
    }

    /***
     * 함수 기능: 학생 탭 맨 위 '저장해 둔 과외' 카드. 저장본이 없으면 null.
     *          상태는 저장하지 않고 구독 상태 · 최근 구독 요청으로 계산한다.
     */
    public TutoringDraftResponse current(Long teacherId) {
        return draftRepository.findByTeacherIdAndStatus(teacherId, TutoringDraftStatus.SAVED)
                .map(draft -> {
                    Optional<PaymentRequest> latest = subscriptionAccessReader.latestSubscriptionRequest(teacherId);
                    return new TutoringDraftResponse(
                            draft.getId(),
                            draft.getStudentName(),
                            cardStatus(subscriptionAccessReader.check(teacherId), latest),
                            latest.map(PaymentRequest::getId).orElse(null),
                            draft.getUpdatedAt(),
                            draft.getPayload());
                })
                .orElse(null);
    }

    /***
     * 함수 기능: 학생 탭 '저장해 둔 과외' 카드의 [지우기] (7.1.1, 토스트 '저장한 과외 정보를 지웠어요').
     *          저장본 행만 지우고 구독 결제 요청은 남긴다. 요청의 저장본 연결(tutoring_draft_id)은 FK ON DELETE SET NULL로 풀린다.
     *          그래서 승인 대기 중에 지워도 입금은 그대로 처리되고, 승인되면 구독만 시작된다 (카드는 다시 생기지 않음).
     *          저장본에 학부모 연락처가 들어 있으므로 상태만 바꾸지 않고 행을 지운다 (탈퇴 처리와 같은 방식).
     * @param teacherId 로그인한 선생님 (= users.id)
     * @param draftId   GET /tutoring-drafts/current의 draftId
     * @throws TutoringException 없거나 남의 것이거나 이미 사용한 저장본이면 TUTORING404_3
     */
    @Transactional
    public void delete(Long teacherId, Long draftId) {
        TutoringDraft draft = draftRepository.findById(draftId)
                .filter(found -> found.getTeacher().getId().equals(teacherId) && found.isSaved())
                .orElseThrow(() -> new TutoringException(TutoringErrorCode.DRAFT_NOT_FOUND));
        draftRepository.delete(draft);
    }

    private TutoringDraftCardStatus cardStatus(SubscriptionAccess access, Optional<PaymentRequest> latest) {
        return switch (access) {
            case USABLE -> TutoringDraftCardStatus.APPROVED;
            case PENDING -> TutoringDraftCardStatus.PENDING;
            case REQUIRED -> latest.filter(request -> request.getStatus() == PaymentRequestStatus.REJECTED).isPresent()
                    ? TutoringDraftCardStatus.REJECTED
                    : TutoringDraftCardStatus.PAYMENT_REQUIRED;
        };
    }
}
