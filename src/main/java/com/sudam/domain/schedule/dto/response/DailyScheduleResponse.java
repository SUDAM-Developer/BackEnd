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

// 그날 일정 · 수업 응답 (5.1.1). 화면 순서대로 선생님 일정 → 그날 수업 → 다가오는 수업이고, 홈 화면은 sessions만 쓴다.
public record DailyScheduleResponse(
        LocalDate date,                           // 고른 날짜
        boolean isToday,                          // 목록 제목 '· 오늘' · 다가오는 수업 표시 여부
        List<TeacherEventResponse> events,        // 그날 선생님 일정 (등록순). tutoringId로 거르면 그 과외 일정만
        List<Lesson> sessions,                    // 그날 수업. 없으면 빈 배열 → '수업이 없는 날이에요'
        List<Lesson> upcoming                     // 오늘일 때만 내일부터 수업 최대 3건 (8주 안, 휴강 포함). 오늘이 아니면 빈 배열
) {

    // 회차 카드 하나. 저장 전 회차는 (scheduleId, originalDate), 저장된 회차는 sessionId로 기록 · 휴강 · 시간 바꾸기 API에 보낸다.
    @Schema(name = "DailyScheduleLesson")
    @Builder
    public record Lesson(
            // 회차 식별
            Long sessionId,                         // 저장된 회차면 값, 계산된 예정 회차면 null
            Long scheduleId,                        // 반복 일정 회차면 값, 보강 · 추가 회차면 null
            LocalDate originalDate,                 // 반복 일정상 원래 날짜

            // 일시
            LocalDate date,                         // 실제 수업 날짜 (시간을 바꾼 회차는 바뀐 날짜)
            @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm")
            LocalTime startTime,                    // 시작 시각 (HH:mm)
            @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm")
            LocalTime endTime,                      // 종료 시각 (HH:mm)
            boolean timeChanged,                    // 시간을 바꾼 회차 ('· 시간 변경')
            boolean pendingTimeChange,              // 시간 바꾸기를 요청했지만 아직 반영 전(카톡을 안 보냈거나 보냈어요를 안 누름)

            // 학생
            Long tutoringId,                        // 과외 ID (점 색)
            String studentName,                     // 학생 이름
            String subjectName,                     // 과목 표시 이름 ('영어 · 수학')
            @Schema(example = "8")
            int gradeLevel,                         // 카드 날짜 기준 현재 학년 (1~12 = 초1~고3, 0 = 기타, 13 이상 = 졸업)
            @Schema(example = "중2")
            String gradeLabel,                      // 학년 라벨 (초1~고3, 13 이상은 졸업, 기타는 직접 입력값)
            List<RegularSchedule> regularSchedules, // 카드 날짜에 적용 중인 정규 일정, 요일 → 시작 시각순

            // 상태
            SessionType sessionType,                // REGULAR · MAKEUP · EXTRA
            SessionStatus status,                   // SCHEDULED · COMPLETED · CANCELED
            boolean hasRecord,                      // 수업 기록이 있으면 true ('기록됨', [기록완료])
            CancelReason cancelReason,              // 휴강 사유. 저장된 휴강 회차만 값, 나머지는 null
            Makeup makeup,                          // 휴강 회차에 걸린 보강 요청. 휴강이 아니거나 요청이 없으면 null

            // 사이클 · 버튼
            Cycle cycle,                            // 'n/N회차' · '새 사이클 n회차'
            LessonAction action                     // 오른쪽 버튼
    ) {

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

    // 휴강 회차에 걸린 보강 요청. 학생 상세 makeup과 달리 그 휴강 회차의 요청을 그대로 보여 주어 지난 보강 · 만료된 요청도 내려 준다.
    @Schema(name = "DailyScheduleMakeup")
    public record Makeup(
            Long makeupRequestId,                          // 보강 요청 ID
            MakeupRequestStatus status,                    // SENT(선택 대기) · SELECTED(날짜 확정) · OTHER_DATE_REQUESTED(다른 날짜 요청)
            LocalDate selectedDate,                        // SELECTED일 때 보강 날짜, 아니면 null
            @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm")
            LocalTime selectedStartTime,                   // SELECTED일 때 보강 시작 시각 (HH:mm), 아니면 null
            @JsonProperty("isExpired") boolean isExpired,  // SENT인데 후보 시작 시각이 모두 지남 (학부모 화면 '후보날짜 만료')
            @JsonProperty("isCandidatesShared")
            boolean isCandidatesShared                     // 지금 후보를 카톡으로 보냈는지. 후보를 저장하고 공유 창을 닫았으면 false
    ) {

        // lastSharedAt: 그 요청으로 마지막에 보낸 보강 카톡 시각. 보낸 적이 없으면 null
        public static Makeup of(MakeupRequest request, LocalDateTime now, LocalDateTime lastSharedAt) {
            Session makeupSession = request.selectedMakeupSession().orElse(null);
            return new Makeup(request.getId(), request.getStatus(),
                    makeupSession == null ? null : makeupSession.getSessionDate(),
                    makeupSession == null ? null : makeupSession.getStartTime(),
                    request.isExpiredAt(now), request.isCandidatesShared(lastSharedAt));
        }
    }

    // 과외의 정규 일정 하나 ('매주 월 18:00').
    public record RegularSchedule(
            @Schema(example = "1")
            int dayOfWeek,       // 1(월)~7(일)
            @Schema(type = "string", example = "18:00")
            @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm")
            LocalTime startTime, // 시작 시각 (HH:mm)
            @Schema(type = "string", example = "19:30")
            @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm")
            LocalTime endTime    // 종료 시각 (HH:mm)
    ) {

        public static RegularSchedule from(TutoringSchedule schedule) {
            return new RegularSchedule(schedule.getDayOfWeek(), schedule.getStartTime(), schedule.getEndTime());
        }
    }

    // 회차의 사이클 정보 ('n/N회차' · '새 사이클 n회차').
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
