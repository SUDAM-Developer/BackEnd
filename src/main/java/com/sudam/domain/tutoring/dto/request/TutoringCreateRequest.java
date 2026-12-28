package com.sudam.domain.tutoring.dto.request;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.sudam.domain.participant.enums.ParticipantLabel;
import com.sudam.domain.tutoring.enums.ParentUpdateFrequency;
import com.sudam.domain.tutoring.enums.PaymentTiming;
import com.sudam.domain.tutoring.enums.ProgressUnit;
import com.sudam.domain.user.enums.Subject;
import com.sudam.global.validation.NoEmoji;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Builder;

import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

// 필드 단위 검증만 여기서 한다. 필드를 넘나드는 규칙(기타 칸, 요일 중복, 번호 중복 등)은 서비스에서 TutoringException으로 던진다.
@Builder
public record TutoringCreateRequest(

        @NotNull(message = "운영 방식을 입력해 주세요.")
        @Valid
        Preset preset,             // 1/5 운영 방식 질문 답

        @NotNull(message = "학생 정보를 입력해 주세요.")
        @Valid
        Student student,           // 학생 이름 · 학년 · 과목

        @NotNull(message = "교재를 입력해 주세요.")
        @Size(min = 1, max = 5, message = "교재는 1~5권까지 입력할 수 있습니다.")
        List<@NotNull(message = "교재 정보를 입력해 주세요.") @Valid TextbookItem> textbooks, // 교재 1~5권

        @NotEmpty(message = "수업 일정을 하나 이상 입력해 주세요.")
        List<@NotNull(message = "수업 일정을 입력해 주세요.") @Valid ScheduleItem> schedules, // 요일별 반복 일정

        @NotNull(message = "정산 정보를 입력해 주세요.")
        @Valid
        Policy policy,             // 정산 회차 · 결제 시점 · 수업료

        @NotNull(message = "계좌 정보를 입력해 주세요.")
        @Valid
        Account account,           // 입금 계좌

        @NotNull(message = "알림 설정을 입력해 주세요.")
        @Valid
        Settings settings,         // 학부모 알림 주기 · 숙제 · 미입금 알림

        @NotNull(message = "초대 정보를 입력해 주세요.")
        @Valid
        Invite invite,             // 학부모 · 학생 번호

        Long draftId,              // [이어서 만들기]로 보낼 때 저장해 둔 과외 ID. 과외가 만들어지면 저장본은 사용됨이 된다
        Long consultStudentId,     // 받지 않는다(상담 학생은 커리큘럼에서 꺼낸다). 값이 오면 서비스가 TUTORING400_4로 거절한다
        Long curriculumId          // [이 커리큘럼으로 과외 만들기](11.4.3)에서 왔으면 그 커리큘럼. 저장하면 커리큘럼 · 상담 학생에 과외가 연결된다
) {

    private static final String PHONE_REGEX = "^010-?\\d{4}-?\\d{4}$";

    public record Preset(
            @NotNull(message = "운영 방식 건너뜀 여부를 입력해 주세요.")
            Boolean skipped,                             // 질문을 건너뛰었으면 true

            ParentUpdateFrequency parentUpdateAnswer     // 근황 빈도 답. skipped가 false면 필수 (서비스에서 검사)
    ) {
    }

    @Builder
    public record Student(
            @NotBlank(message = "학생 이름을 입력해 주세요.")
            @Size(min = 1, max = 10, message = "학생 이름은 1~10자로 입력해 주세요.")
            @NoEmoji(message = "학생 이름에는 이모지를 쓸 수 없습니다.")
            String name,                                 // 학생 이름

            @NotNull(message = "학년을 선택해 주세요.")
            @Min(value = 0, message = "학년을 확인해 주세요.")
            @Max(value = 12, message = "학년을 확인해 주세요.")
            Integer gradeLevel,                          // 0~12 (0 = 기타)

            @Size(max = 10, message = "학년은 10자 이내로 입력해 주세요.")
            String gradeOther,                           // 학년 기타 입력. gradeLevel이 0이면 필수 (서비스에서 검사)

            @NotEmpty(message = "과목을 하나 이상 선택해 주세요.")
            List<@NotNull(message = "과목을 선택해 주세요.") Subject> subjects, // 과목 1개 이상

            @Size(max = 10, message = "과목은 10자 이내로 입력해 주세요.")
            String subjectOther                          // 과목 기타 입력. subjects에 OTHER가 있으면 필수 (서비스에서 검사)
    ) {
    }

    public record TextbookItem(
            @NotBlank(message = "교재 이름을 입력해 주세요.")
            @Size(min = 1, max = 20, message = "교재 이름은 1~20자로 입력해 주세요.")
            String name,                                 // 교재 이름

            @NotNull(message = "진도 단위를 선택해 주세요.")
            ProgressUnit progressUnit,                   // 진도 단위

            @Size(max = 5, message = "단위 이름은 5자 이내로 입력해 주세요.")
            String customUnitLabel,                      // 직접 정한 단위 이름. progressUnit이 CUSTOM이면 필수 (서비스에서 검사)

            @Min(value = 0, message = "시작 진도는 0 이상이어야 합니다.")
            Integer startPosition                        // 시작 진도. 없으면 서비스가 0으로 저장한다
    ) {
    }

    public record ScheduleItem(
            @NotNull(message = "요일을 선택해 주세요.")
            @Min(value = 1, message = "요일을 확인해 주세요.")
            @Max(value = 7, message = "요일을 확인해 주세요.")
            Integer dayOfWeek,                           // 1(월)~7(일)

            @NotNull(message = "시작 시간을 입력해 주세요.")
            @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm")
            LocalTime startTime,                         // 시작 시각 (HH:mm). 10분 단위 · 시작 < 종료는 서비스에서 검사

            @NotNull(message = "종료 시간을 입력해 주세요.")
            @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm")
            LocalTime endTime                            // 종료 시각 (HH:mm)
    ) {
    }

    public record Policy(
            @NotNull(message = "정산 회차를 입력해 주세요.")
            @Min(value = 1, message = "정산 회차는 1~20회로 입력해 주세요.")
            @Max(value = 20, message = "정산 회차는 1~20회로 입력해 주세요.")
            Integer settlementSessionCount,              // 정산 회차 1~20

            @NotNull(message = "결제 시점을 선택해 주세요.")
            PaymentTiming paymentTiming,                 // PREPAID(선불) · POSTPAID(후불)

            @NotNull(message = "수업료를 입력해 주세요.")
            @Min(value = 10_000, message = "수업료는 10,000원 이상이어야 합니다.")
            @Max(value = 10_000_000, message = "수업료는 10,000,000원 이하여야 합니다.")
            Integer tuitionFee                           // 정산 회차당 수업료 (원)
    ) {
    }

    @Builder
    public record Account(
            @Pattern(regexp = "^\\d{3}$", message = "은행 코드는 숫자 3자리로 입력해 주세요.")
            String bankCode,                             // 은행 목록(GET /api/v1/banks)의 코드. 있으면 코드가 기준이고, '기타' 직접 입력이면 비운다

            @NotBlank(message = "은행을 입력해 주세요.")
            @Size(min = 1, max = 20, message = "은행 이름은 1~20자로 입력해 주세요.")
            String bankName,                             // 은행 이름

            @NotNull(message = "계좌번호를 입력해 주세요.")
            @Pattern(regexp = "^(?=(?:\\D*\\d){10,14}\\D*$)[0-9-]+$", message = "계좌번호를 확인해 주세요.")
            String accountNumber,                        // 숫자와 하이픈만, 숫자는 10~14자리

            @NotBlank(message = "예금주를 입력해 주세요.")
            @Size(min = 1, max = 20, message = "예금주는 1~20자로 입력해 주세요.")
            @NoEmoji(message = "예금주에는 이모지를 쓸 수 없습니다.")
            String accountHolder                         // 예금주
    ) {
    }

    public record Settings(
            @NotNull(message = "학부모 알림 주기를 선택해 주세요.")
            ParentUpdateFrequency parentUpdateFrequency, // 학부모 근황 알림 주기

            @NotNull(message = "숙제 알림 여부를 입력해 주세요.")
            Boolean homeworkNotifyEnabled,               // 학생 숙제 알림. 학생 번호가 없으면 false로 저장한다

            Boolean unpaidReminderEnabled                // 미입금 알림. 없으면 false로 저장한다
    ) {
    }

    public record Invite(
            @NotNull(message = "학부모 정보를 입력해 주세요.")
            @Size(min = 1, max = 2, message = "학부모는 1~2명까지 초대할 수 있습니다.")
            List<@NotNull(message = "학부모 정보를 입력해 주세요.") @Valid ParentItem> parents, // 학부모 1~2명

            @Pattern(regexp = PHONE_REGEX, message = "학생 번호를 확인해 주세요.")
            String studentPhone                          // 학생 번호 (선택)
    ) {

        // 학생 번호는 선택이다. 없으면 빈 Optional.
        public Optional<String> normalizedStudentPhone() {
            return Optional.ofNullable(studentPhone).map(TutoringCreateRequest::stripHyphen);
        }
    }

    public record ParentItem(
            @NotNull(message = "학부모 번호를 입력해 주세요.")
            @Pattern(regexp = PHONE_REGEX, message = "학부모 번호를 확인해 주세요.")
            String phone,                                // 학부모 번호 (하이픈은 지우고 저장)

            ParticipantLabel label                       // MOTHER · FATHER · GUARDIAN. 없으면 GUARDIAN으로 저장한다
    ) {

        public String normalizedPhone() {
            return stripHyphen(phone);
        }
    }

    private static String stripHyphen(String phone) {
        return phone.replace("-", "");
    }
}
