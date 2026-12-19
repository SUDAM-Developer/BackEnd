package com.sudam.domain.record.dto.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.sudam.domain.record.entity.SessionProgress;
import com.sudam.domain.record.entity.SessionRecord;
import com.sudam.domain.record.enums.HomeworkResult;
import com.sudam.domain.record.enums.Understanding;
import com.sudam.domain.session.enums.SessionType;
import com.sudam.domain.session.service.LessonSlot;
import com.sudam.domain.session.service.SlotCycle;
import com.sudam.domain.tutoring.entity.Textbook;
import com.sudam.domain.tutoring.enums.ProgressUnit;
import lombok.Builder;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

// 회차 기록 화면 조회 응답
@Builder
public record RecordFormResponse(
        Long sessionId, // 저장된 회차(보강 · 시간 변경 · 기록한 회차)의 ID. 저장 전 정규 회차면 null
        Long scheduleId, // 반복 일정 ID. 보강 회차면 null
        LocalDate originalDate, // 일정상 원래 날짜. 보강 회차면 null
        LocalDate sessionDate, // 실제 수업 날짜
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm") LocalTime startTime, // 실제 시작 시각 (시간 변경이면 바뀐 시각)
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm") LocalTime endTime, // 실제 종료 시각
        SessionType sessionType, // 정규 · 보강 · 추가
        String studentName,
        boolean sameDayCancelRecognized, // 진행 중 사이클 정책의 학생 당일 취소 인정 여부. 휴강 시트 안내 문구용
        int noInCycle, // 사이클 안 순번 (일정 탭 카드의 'n/N회차'와 같은 계산)
        CycleSummary cycle, // 회차가 속한 사이클 현황
        List<TextbookItem> textbooks, // 과외 교재. 교재 ID 순
        String previousHomework, // 직전 기록의 다음 숙제. 지난 기록이 없거나 숙제를 적지 않았으면 null
        RecordDetail record, // 기록한 회차(수정 모드)의 저장된 기록. 기록 전 회차면 null
        Long sameDayRecordSessionId, // 날짜로 열었을 때 그날 이미 기록한 회차. 있으면 [덮어쓰기](PUT) / [추가 회차로 저장]을 묻는다
        NearbyLesson nearbyLesson // 날짜로 열었을 때 ±3일 안에서 가장 가까운 미기록 정규 회차. 다른 날이면 [그 수업으로] / [추가 회차로]를 묻는다
) {

    @Builder
    public record CycleSummary(
            int cycleNo, // 사이클 번호 (과외 안에서 1부터)
            int recognizedCount, // 지금까지 이 사이클에 쌓인 인정 회차 수 (이번 회차 제외)
            int settlementSessionCount // 이 사이클의 정산 회차
    ) {
    }

    @Builder
    public record TextbookItem(
            Long textbookId,
            String name,
            ProgressUnit progressUnit, // 진도 단위. CUSTOM이면 customUnitLabel을 단위로 쓴다
            String customUnitLabel,
            int lastPosition // 지난 기록의 끝 진도. 기록이 없으면 교재의 시작 진도(textbooks.start_position)
    ) {

        public static TextbookItem of(Textbook textbook, int lastPosition) {
            return TextbookItem.builder()
                    .textbookId(textbook.getId())
                    .name(textbook.getName())
                    .progressUnit(textbook.getProgressUnit())
                    .customUnitLabel(textbook.getCustomUnitLabel())
                    .lastPosition(lastPosition)
                    .build();
        }
    }

    @Builder
    public record RecordDetail(
            Understanding understanding,
            HomeworkResult previousHomeworkResult, // 첫 회차이거나 지난 숙제가 없었으면 null
            String nextHomework,
            String observationMemo,
            List<ProgressItem> progress // 교재별 진도. 교재 ID 순이고 [안 함]인 교재는 없다
    ) {

        public static RecordDetail of(SessionRecord record, List<SessionProgress> progress) {
            List<ProgressItem> items = progress.stream()
                    .map(item -> ProgressItem.builder()
                            .textbookId(item.getTextbook().getId())
                            .startPosition(item.getStartPosition())
                            .endPosition(item.getEndPosition())
                            .build())
                    .toList();
            return RecordDetail.builder()
                    .understanding(record.getUnderstanding())
                    .previousHomeworkResult(record.getPreviousHomeworkResult())
                    .nextHomework(record.getNextHomework())
                    .observationMemo(record.getObservationMemo())
                    .progress(items)
                    .build();
        }
    }

    @Builder
    public record ProgressItem(
            Long textbookId,
            int startPosition,
            int endPosition
    ) {
    }

    // [그 수업으로]에 보낼 회차. 저장 API에 sessionId 또는 (scheduleId, originalDate) + recordDate로 보낸다
    @Builder
    public record NearbyLesson(
            Long sessionId, // 저장된 회차(시간 변경)면 값, 저장 전 정규 회차면 null
            Long scheduleId, // 반복 일정 ID
            LocalDate originalDate, // 일정상 원래 날짜
            LocalDate date // 실제 예정 날짜 ("O월 O일 수업으로 기록할까요?")
    ) {

        public static NearbyLesson from(LessonSlot lesson) {
            return NearbyLesson.builder()
                    .sessionId(lesson.sessionId())
                    .scheduleId(lesson.scheduleId())
                    .originalDate(lesson.originalDate())
                    .date(lesson.date())
                    .build();
        }
    }

    public static RecordFormResponse of(LessonSlot lesson, String studentName, boolean sameDayCancelRecognized,
                                        SlotCycle cycle, List<TextbookItem> textbooks, String previousHomework,
                                        RecordDetail record) {
        return RecordFormResponse.builder()
                .sessionId(lesson.sessionId())
                .scheduleId(lesson.scheduleId())
                .originalDate(lesson.originalDate())
                .sessionDate(lesson.date())
                .startTime(lesson.startTime())
                .endTime(lesson.endTime())
                .sessionType(lesson.sessionType())
                .studentName(studentName)
                .sameDayCancelRecognized(sameDayCancelRecognized)
                .noInCycle(cycle.noInCycle())
                .cycle(CycleSummary.builder()
                        .cycleNo(cycle.cycleNo())
                        .recognizedCount(cycle.recognizedCount())
                        .settlementSessionCount(cycle.settlementSessionCount())
                        .build())
                .textbooks(List.copyOf(textbooks))
                .previousHomework(previousHomework)
                .record(record)
                .build();
    }

    // 날짜로 연 기록 화면. 추가 회차 기준이라 회차 참조 · 시각이 없고, 번호는 지금 기록하면 될 번호(인정 수 + 1)다.
    public static RecordFormResponse ofDate(LocalDate date, String studentName, boolean sameDayCancelRecognized,
                                            CycleSummary cycle, List<TextbookItem> textbooks, String previousHomework,
                                            Long sameDayRecordSessionId, NearbyLesson nearbyLesson) {
        return RecordFormResponse.builder()
                .sessionDate(date)
                .sessionType(SessionType.EXTRA)
                .studentName(studentName)
                .sameDayCancelRecognized(sameDayCancelRecognized)
                .noInCycle(cycle.recognizedCount() + 1)
                .cycle(cycle)
                .textbooks(List.copyOf(textbooks))
                .previousHomework(previousHomework)
                .sameDayRecordSessionId(sameDayRecordSessionId)
                .nearbyLesson(nearbyLesson)
                .build();
    }
}
