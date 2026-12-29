package com.sudam.domain.tutoring.dto.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.sudam.domain.makeup.enums.MakeupRequestStatus;
import com.sudam.domain.participant.enums.ParticipantLabel;
import com.sudam.domain.participant.enums.ParticipantRole;
import com.sudam.domain.session.enums.SessionType;
import com.sudam.domain.tutoring.enums.ParentUpdateFrequency;
import com.sudam.domain.tutoring.enums.PaymentTiming;
import com.sudam.domain.tutoring.enums.PresetType;
import com.sudam.domain.tutoring.enums.ProgressUnit;
import com.sudam.domain.tutoring.enums.ReceiveStatus;
import com.sudam.domain.tutoring.enums.TutoringStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/**
 * 학생 상세 (T-17). 카드 순서(정산 조건 → 변경 이력 → 교재 → 커리큘럼 → 공유 설정 → 받는 사람 → 일정)에 맞춰 한 번에 내려준다.
 * 수업 종료 시트 금액(endPreview)은 종료 API와 같은 계산(TutoringEndCalculator)이다.
 *
 * @param tutoringId    과외 ID
 * @param status        ACTIVE · ENDED
 * @param endedAt       종료 시각. 수업 중이면 null
 * @param student       제목 · 부제 ('고1 · 영어')
 * @param cycle         진행 중 사이클 (학생 목록과 같은 값)
 * @param currentPolicy 진행 중 사이클에 적용되는 정산 조건
 * @param scheduledPolicy 다음 사이클부터 적용될 수업료 ('OOO원 적용 예정' 배지). 없으면 null
 * @param policyHistory 정산 조건 변경 이력, 최신순 (예정 줄 포함). 1줄뿐이면 화면은 이력 칸을 숨긴다
 * @param textbooks     교재 (등록 순)
 * @param curriculum    커리큘럼 카드 (7.2.3). 확정 연결 전이면 linked=false, 커리큘럼이 없으면 null
 * @param curriculumDraft 학생 정보만 저장하고 커리큘럼은 아직 없을 때(입금 확인 중) 이어갈 상담 학생. 없으면 null
 * @param settings      공유 설정
 * @param receivers     받는 사람. 학부모 먼저, 같은 역할은 등록 순
 * @param schedules     오늘 적용 중인 반복 일정. 요일 → 시작 시각 순
 * @param upcoming      일정 카드. 수업 중이고 동의한 학부모가 있을 때만, 아니면 null
 * @param endPreview    [수업 종료] 시트 금액. 수업 중일 때만, 종료한 과외는 null
 */
public record TutoringDetailResponse(
        Long tutoringId,
        TutoringStatus status,
        LocalDateTime endedAt,
        Student student,
        CycleItem cycle,
        Policy currentPolicy,
        ScheduledPolicy scheduledPolicy,
        List<PolicyHistoryItem> policyHistory,
        List<TextbookItem> textbooks,
        CurriculumCard curriculum,
        CurriculumDraft curriculumDraft,
        Settings settings,
        List<Receiver> receivers,
        List<Schedule> schedules,
        Upcoming upcoming,
        EndPreview endPreview
) {

    // gradeLevel은 오늘 기준 학년. needsGuardianConsent는 현재 학년 초1~중2 · 학년 기타(만 14세 미만)
    public record Student(String name, int gradeLevel, String gradeLabel, String gradeOther, String subjectName,
                          boolean needsGuardianConsent) {
    }

    public record CycleItem(int cycleNo, int recognizedCount, int settlementSessionCount) {
    }

    public record Policy(Long policyId, int settlementSessionCount, PaymentTiming paymentTiming, int tuitionFee,
                         int unitPrice, boolean sameDayCancelRecognized, Account account) {
    }

    // 선생님 본인 계좌라 전체 번호를 준다 (T-17 '국민 123-456-789012'). bankName은 은행 목록 표시 이름
    public record Account(String bankCode, String bankName, String accountNumber, String accountHolder) {
    }

    // lastPosition: 오늘까지 기록한 마지막 진도, 기록이 없으면 시작 진도
    public record TextbookItem(Long textbookId, String name, ProgressUnit progressUnit, String customUnitLabel,
                               int lastPosition, boolean ended) {
    }

    public record Settings(ParentUpdateFrequency parentUpdateFrequency, boolean homeworkNotifyEnabled,
                           boolean unpaidReminderEnabled, PresetType presetType) {
    }

    // 화면에 번호 · 링크가 없어 담지 않는다. [초대 링크 다시 보내기]는 POST /shares
    public record Receiver(Long participantId, ParticipantRole role, ParticipantLabel label,
                           ReceiveStatus receiveStatus) {
    }

    // 시각은 학생 목록과 같은 HH:mm
    public record Schedule(Long scheduleId, int dayOfWeek,
                           @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm") LocalTime startTime,
                           @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm") LocalTime endTime) {
    }

    public record Upcoming(NextLesson nextLesson, Makeup makeup) {
    }

    public record NextLesson(LocalDate date,
                             @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm") LocalTime startTime,
                             @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm") LocalTime endTime,
                             SessionType sessionType, boolean timeChanged) {
    }

    // 날짜가 정해지기 전(SENT · OTHER_DATE_REQUESTED)이면 selectedDate · selectedStartTime이 null.
    // isCandidatesShared는 지금 후보를 카톡으로 보냈는지 (후보를 저장하고 공유 창을 닫았으면 false)
    public record Makeup(Long makeupRequestId, MakeupRequestStatus status, LocalDate selectedDate,
                         @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm") LocalTime selectedStartTime,
                         @JsonProperty("isCandidatesShared") boolean isCandidatesShared) {
    }

    /**
     * 다음 사이클부터 적용될 수업료 (2.5.1).
     *
     * @param effectiveFromDate 다음 사이클 첫 수업 예상일. 예측할 수 없으면 null
     */
    public record ScheduledPolicy(Long policyId, int effectiveCycleNo, LocalDate effectiveFromDate, int tuitionFee,
                                  int unitPrice) {
    }

    /**
     * 변경 이력 한 줄. 'O월 O일 첫 사이클부터 · N회차 · 선불 · OOO원' / 예정이면 'O월 O일 사이클부터 · OOO원 적용 예정'.
     *
     * @param effectiveFromDate 적용된 줄은 그 사이클 시작일, 예정 줄은 다음 사이클 첫 수업 예상일 (모르면 null)
     * @param scheduled         아직 적용 전인 예정 줄
     */
    public record PolicyHistoryItem(Long policyId, int effectiveCycleNo, LocalDate effectiveFromDate,
                                    int settlementSessionCount, PaymentTiming paymentTiming, int tuitionFee,
                                    boolean scheduled) {
    }

    /**
     * 수업 종료 시트 문구 (7.1.2). 후불 '인정 n회 × 회당 OOO원 = OOO원을 마지막 교육비로 안내해요.' /
     * 선불 입금 '선불로 받은 N회 중 n회를 진행했어요. 남은 k회 × 회당 OOO원 = OOO원은 앱 밖에서 직접 돌려 드려요.' (k = 0이면 환불 줄 생략) /
     * 인정 0회면 버튼 하나 [수업 종료].
     *
     * @param recognizedCount  이번 사이클 인정 회차 n
     * @param finalAmount      종료 후 이번 사이클에 받을 금액 (후불 마지막 정산 · 선불 입금 전이면 바뀐 청구액)
     * @param refundableAmount 선불로 이미 받았으면 남은 회차 × 회당 단가, 아니면 0
     * @param prepaidPaid      선불 이번 사이클 청구에 입금이 있는지
     */
    public record EndPreview(int recognizedCount, int settlementSessionCount, int unitPrice,
                             PaymentTiming paymentTiming, int finalAmount, int refundableAmount,
                             boolean prepaidPaid) {
    }

    /**
     * 커리큘럼 카드 (7.2.3, HI-FI T-17): 목표 · 기간 + [커리큘럼 보기] → GET /api/v1/curricula/{curriculumId}.
     *
     * @param goalLine       '중위권 → 12월 기말고사 내신 대비'
     * @param periodLabel    '3개월'
     * @param frequencyLabel '주 2회'
     */
    public record CurriculumCard(Long curriculumId, String goalLine, String periodLabel, String frequencyLabel,
                                 boolean linked) {
    }

    // [학생 정보로 커리큘럼 받기]를 이어갈 상담 학생 (GET /consult-students/{consultStudentId})
    public record CurriculumDraft(Long consultStudentId) {
    }
}
