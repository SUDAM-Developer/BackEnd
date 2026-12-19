package com.sudam.domain.schedule.dto.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.sudam.domain.makeup.entity.MakeupRequest;
import com.sudam.domain.makeup.enums.MakeupRequestStatus;
import com.sudam.domain.schedule.enums.LessonAction;
import com.sudam.domain.session.entity.Session;
import com.sudam.domain.session.enums.CancelReason;
import com.sudam.domain.session.enums.SessionStatus;
import com.sudam.domain.session.enums.SessionType;
import com.sudam.domain.session.service.LessonSlot;
import com.sudam.domain.session.service.SlotCycle;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringSchedule;
import com.sudam.domain.tutoring.service.GradeLabel;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/**
 * 그날 일정 · 수업 응답 (5.1.1). 순서는 화면과 같다: 선생님 일정 → 그날 수업(시각순) → 오늘이면 다가오는 수업 3건.
 * 홈 화면 오늘 수업도 date 없이 불러 sessions만 쓴다.
 */
public record DailyScheduleResponse(
        LocalDate date,                           // 고른 날짜
        boolean isToday,                          // 목록 제목 '· 오늘' · 다가오는 수업 표시 여부
        List<TeacherEventResponse> events,        // 그날 선생님 일정 (등록순). tutoringId로 거르면 그 과외 일정만
        List<Lesson> sessions,                    // 그날 수업. 없으면 빈 배열 → '수업이 없는 날이에요'
        List<Lesson> upcoming                     // 오늘일 때만 지금 이후 수업 최대 3건 (8주 안, 휴강 포함). 오늘이 아니면 빈 배열
) {

    /**
     * 회차 카드 하나. 저장 전 회차는 (scheduleId, originalDate), 저장된 회차는 sessionId로 기록 · 휴강 · 시간 바꾸기 API에 보낸다.
     */
    @Schema(name = "DailyScheduleLesson")
    @Builder
    public record Lesson(
            Long sessionId,                         // 저장된 회차면 값, 계산된 예정 회차면 null
            Long scheduleId,                        // 반복 일정 회차면 값, 보강 · 추가 회차면 null
            LocalDate originalDate,                 // 반복 일정상 원래 날짜
            LocalDate date,                         // 실제 수업 날짜 (시간을 바꾼 회차는 바뀐 날짜)
            @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm")
            LocalTime startTime,                    // 시작 시각 (HH:mm)
            @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm")
            LocalTime endTime,                      // 종료 시각 (HH:mm)
            Long tutoringId,                        // 과외 ID (점 색)
            String studentName,                     // 학생 이름
            String subjectName,                     // 과목 표시 이름 ('영어 · 수학')
            SessionType sessionType,                // REGULAR · MAKEUP · EXTRA
            SessionStatus status,                   // SCHEDULED · COMPLETED · CANCELED
            CancelReason cancelReason,              // 휴강 사유. 저장된 휴강 회차만 값, 나머지는 null
            boolean hasRecord,                      // 수업 기록이 있으면 true ('기록됨', [기록완료])
            boolean timeChanged,                    // 시간을 바꾼 회차 ('· 시간 변경')
            boolean pendingTimeChange,              // 시간 바꾸기를 요청했지만 아직 반영 전(카톡을 안 보냈거나 보냈어요를 안 누름)
            Makeup makeup,                          // 휴강 회차에 걸린 보강 요청. 휴강이 아니거나 요청이 없으면 null
            @Schema(description = "카드 날짜 기준 현재 학년 (1~12 = 초1~고3, 0 = 기타). 3월마다 하나씩 오르고 13 이상은 고3을 넘김(졸업)",
                    example = "8")
            int gradeLevel,                         // 카드 날짜 기준 현재 학년 (1~12 = 초1~고3, 0 = 기타, 13 이상 = 졸업)
            @Schema(description = "학년 라벨 (초1~고3, 13 이상은 졸업, 기타는 직접 입력값)", example = "중2")
            String gradeLabel,                      // 학년 라벨 (초1~고3, 13 이상은 졸업, 기타는 직접 입력값)
            @Schema(description = "카드 날짜에 적용 중인 과외의 정규 일정, 요일 → 시작 시각순. 홈 카드의 '매주 월 · 금 18:00'")
            List<RegularSchedule> regularSchedules, // 카드 날짜에 적용 중인 정규 일정, 요일 → 시작 시각순
            Cycle cycle,                            // 'n/N회차' · '새 사이클 n회차'
            LessonAction action                     // 오른쪽 버튼
    ) {

        /***
         * 함수 기능: 계산기 회차 하나와 그 과외 정보를 회차 카드로 만든다. 학년은 카드 날짜 기준으로 계산한다.
         *          cancelReason · makeup은 저장된 휴강 회차에만 채운다.
         * @param slot             회차
         * @param tutoring         회차의 과외
         * @param cycle            회차의 사이클 정보 (CycleTimeline#cycleOf)
         * @param regularSchedules 카드 날짜에 적용 중인 정규 일정 (정렬된 것)
         * @param hasRecord        수업 기록이 있는지
         * @param action           오른쪽 버튼
         * @param pendingTimeChange 반영 전 시간 바꾸기 요청이 있는지
         * @param cancelReason     휴강 사유. 휴강 회차가 아니면 null
         * @param makeup           휴강 회차에 걸린 보강 요청. 없으면 null
         * @return 회차 카드
         */
        public static Lesson of(LessonSlot slot, Tutoring tutoring, SlotCycle cycle,
                                List<RegularSchedule> regularSchedules, boolean hasRecord, LessonAction action,
                                boolean pendingTimeChange, CancelReason cancelReason, Makeup makeup) {
            int gradeLevel = GradeLabel.currentLevel(tutoring.getGradeLevel(), tutoring.getGradeSchoolYear(),
                    slot.date());
            return Lesson.builder()
                    .sessionId(slot.sessionId())
                    .scheduleId(slot.scheduleId())
                    .originalDate(slot.originalDate())
                    .date(slot.date())
                    .startTime(slot.startTime())
                    .endTime(slot.endTime())
                    .tutoringId(tutoring.getId())
                    .studentName(tutoring.getStudentName())
                    .subjectName(tutoring.subjectNames())
                    .sessionType(slot.sessionType())
                    .status(slot.status())
                    .cancelReason(cancelReason)
                    .hasRecord(hasRecord)
                    .timeChanged(slot.timeChanged())
                    .pendingTimeChange(pendingTimeChange)
                    .makeup(makeup)
                    .gradeLevel(gradeLevel)
                    .gradeLabel(GradeLabel.label(gradeLevel, tutoring.getGradeOther()))
                    .regularSchedules(regularSchedules)
                    .cycle(Cycle.from(cycle))
                    .action(action)
                    .build();
        }
    }

    /**
     * 휴강 회차에 걸린 보강 요청 ('휴강 · 보강 12/18 20:00' / '휴강 · 선택 대기').
     * 학생 상세 일정 카드의 makeup과 같은 모양에 isExpired를 더했다. 상세는 진행 중인 요청 하나만 보여 주지만
     * 이 카드는 그 휴강 회차의 요청을 그대로 보여 주므로, 지난 보강 · 후보가 모두 지난 요청도 내려 준다.
     */
    @Schema(name = "DailyScheduleMakeup")
    public record Makeup(
            Long makeupRequestId,                          // 보강 요청 ID
            MakeupRequestStatus status,                    // SENT(선택 대기) · SELECTED(날짜 확정) · OTHER_DATE_REQUESTED(다른 날짜 요청)
            LocalDate selectedDate,                        // SELECTED일 때 보강 날짜, 아니면 null
            @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm")
            LocalTime selectedStartTime,                   // SELECTED일 때 보강 시작 시각 (HH:mm), 아니면 null
            @JsonProperty("isExpired") boolean isExpired   // SENT인데 후보 시작 시각이 모두 지남 (학부모 화면 '후보날짜 만료')
    ) {

        /***
         * 함수 기능: 보강 요청을 휴강 카드의 보강 표시로 만든다. 만료는 서버 시각으로 계산한다.
         * @param request 보강 요청 (확정이면 보강 회차를 함께 읽은 것)
         * @param now     서버 현재 시각
         * @return 보강 표시
         */
        public static Makeup of(MakeupRequest request, LocalDateTime now) {
            Session makeupSession = request.selectedMakeupSession().orElse(null);
            return new Makeup(request.getId(), request.getStatus(),
                    makeupSession == null ? null : makeupSession.getSessionDate(),
                    makeupSession == null ? null : makeupSession.getStartTime(),
                    request.isExpiredAt(now));
        }
    }

    /**
     * 과외의 정규 일정 하나 ('매주 월 18:00').
     */
    public record RegularSchedule(
            @Schema(description = "요일 1(월)~7(일)", example = "1")
            int dayOfWeek,       // 1(월)~7(일)
            @Schema(description = "시작 시각 (HH:mm)", type = "string", example = "18:00")
            @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm")
            LocalTime startTime, // 시작 시각 (HH:mm)
            @Schema(description = "종료 시각 (HH:mm)", type = "string", example = "19:30")
            @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm")
            LocalTime endTime    // 종료 시각 (HH:mm)
    ) {

        public static RegularSchedule from(TutoringSchedule schedule) {
            return new RegularSchedule(schedule.getDayOfWeek(), schedule.getStartTime(), schedule.getEndTime());
        }
    }

    /**
     * 회차의 사이클 정보.
     */
    @Schema(name = "DailyScheduleCycle")
    public record Cycle(
            int cycleNo,                                     // 소속(예측이면 예상) 사이클 번호
            Integer noInCycle,                               // 사이클 안 번호. 미인정 휴강이면 null
            int recognizedCount,                             // 그 사이클의 인정 회차 수
            int settlementSessionCount,                      // 그 사이클의 정산 회차
            boolean startsNewCycle,                          // 예측상 다음 사이클의 첫 회차 ('새 사이클 1회차')
            @JsonProperty("isPredicted") boolean isPredicted // 아직 기록하지 않아 번호가 예측값
    ) {

        public static Cycle from(SlotCycle cycle) {
            return new Cycle(cycle.cycleNo(), cycle.noInCycle(), cycle.recognizedCount(),
                    cycle.settlementSessionCount(), cycle.startsNewCycle(), cycle.isPredicted());
        }
    }
}
