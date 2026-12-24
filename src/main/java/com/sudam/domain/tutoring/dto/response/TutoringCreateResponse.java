package com.sudam.domain.tutoring.dto.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.sudam.domain.invoice.entity.Invoice;
import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.ParticipantLabel;
import com.sudam.domain.participant.enums.ParticipantRole;
import com.sudam.domain.session.service.LessonSlot;
import com.sudam.domain.tutoring.enums.PresetType;
import lombok.Builder;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

@Builder
public record TutoringCreateResponse(
        Long tutoringId,                                          // 만든 과외 ID
        Long cycleId,                                             // 함께 연 사이클 1의 ID
        PresetType presetType,                                    // 운영 방식 판정 결과 (THOROUGH · SIMPLE · MINIMAL)
        @JsonProperty("isFirstTutoring") boolean isFirstTutoring, // 이 선생님의 첫 과외면 true
        FirstLesson firstLesson,                                  // 오늘을 포함해 가장 빠른 회차
        List<ParticipantItem> participants,                       // 학부모(요청 순) → 학생(번호가 있을 때만)
        @JsonProperty("hasPlan") boolean hasPlan,                 // 커리큘럼으로 만들었으면 true
        FirstInvoice firstInvoice,                                // 선불 첫 청구. 후불이면 null
        boolean studentInviteQueued                               // 학생 초대 카톡을 이어서 보낼 수 있으면 true (학생 참여자가 있고 중3 이상).
) {

    public record FirstLesson(
            LocalDate date,     // 수업 날짜
            int dayOfWeek,      // 1(월)~7(일)
            @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm")
            LocalTime startTime // 시작 시각 (HH:mm)
    ) {

        public static FirstLesson from(LessonSlot slot) {
            return new FirstLesson(slot.date(), slot.date().getDayOfWeek().getValue(), slot.startTime());
        }
    }

    public record ParticipantItem(
            Long participantId,     // 참여자 ID (초대 카톡 POST /shares의 participantId)
            ParticipantRole role,   // PARENT · STUDENT
            ParticipantLabel label, // 학부모 호칭. 학생은 null
            String linkUrl          // 참여자별 초대 링크 (학부모 /l/{token}, 학생 /s/{token})
    ) {

        public static ParticipantItem of(Participant participant, String linkUrl) {
            return new ParticipantItem(participant.getId(), participant.getRole(), participant.getLabel(), linkUrl);
        }
    }

    @Builder
    public record FirstInvoice(
            Long invoiceId,      // 청구 ID
            String invoiceName,  // '첫 {정산 회차}회차'
            int amount,          // 청구 금액
            String bankCode,     // 은행 코드. 목록에 없는 은행이면 null
            String bankName,     // 은행 이름
            String accountLast4, // 계좌번호 끝 4자리 (전체 번호는 내려주지 않는다)
            String accountHolder // 예금주
    ) {

        public static FirstInvoice of(Invoice invoice, int settlementSessionCount) {
            return FirstInvoice.builder()
                    .invoiceId(invoice.getId())
                    .invoiceName("첫 " + settlementSessionCount + "회차")
                    .amount(invoice.getAmount())
                    .bankCode(invoice.getBankCode())
                    .bankName(invoice.getBankName())
                    .accountLast4(invoice.getAccountLast4())
                    .accountHolder(invoice.getAccountHolder())
                    .build();
        }
    }
}
