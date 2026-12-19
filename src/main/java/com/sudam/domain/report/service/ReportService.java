package com.sudam.domain.report.service;

import com.sudam.domain.cycle.entity.Cycle;
import com.sudam.domain.participant.dto.response.ParentResponse;
import com.sudam.domain.participant.repository.ParticipantRepository;
import com.sudam.domain.report.dto.response.ReportDeliveryListResponse;
import com.sudam.domain.report.dto.response.ReportResponse;
import com.sudam.domain.report.entity.SettlementReport;
import com.sudam.domain.report.exception.ReportException;
import com.sudam.domain.report.exception.code.ReportErrorCode;
import com.sudam.domain.report.repository.SettlementReportProgressRepository;
import com.sudam.domain.report.repository.ReportFirstViewedAt;
import com.sudam.domain.report.repository.SettlementReportRepository;
import com.sudam.domain.report.repository.SettlementReportViewRepository;
import com.sudam.domain.session.repository.CycleRecognizedPeriod;
import com.sudam.domain.session.repository.SessionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 정산 리포트 조회 서비스. 리포트를 만든 과외의 선생님만 볼 수 있다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReportService {

    private final SettlementReportRepository settlementReportRepository;
    private final SettlementReportProgressRepository settlementReportProgressRepository;
    private final SessionRepository sessionRepository;
    private final SettlementReportViewRepository settlementReportViewRepository;
    private final ParticipantRepository participantRepository;

    /***
     * 함수 기능: 선생님의 정산 리포트 목록(발송 현황)을 최근에 만든 순으로 조회한다.
     * @param teacherId 로그인한 선생님 (= users.id)
     * @return 리포트 목록 응답. 리포트가 없으면 빈 목록
     */
    public ReportDeliveryListResponse listDeliveries(Long teacherId) {
        List<SettlementReport> reports = settlementReportRepository.findAllOfTeacher(teacherId);
        // 선생님의 정산 리포트가 없다면 빈 목록을 돌려준다.
        if (reports.isEmpty()) {
            return new ReportDeliveryListResponse(List.of());
        }

        // 리포트마다 인정 회차 기간을 따로 조회하지 않도록 사이클 ID로 한 번에 모은다.
        List<Long> cycleIds = reports.stream().map(report -> report.getCycle().getId()).toList();
        Map<Long, CycleRecognizedPeriod> periodByCycleId = sessionRepository.findRecognizedPeriods(cycleIds).stream()
                .collect(Collectors.toMap(CycleRecognizedPeriod::cycleId, Function.identity()));

        // 열람 시각도 리포트 ID로 한 번에 모은다. 기록이 없는 리포트는 null(안 읽음)이 된다.
        List<Long> reportIds = reports.stream().map(SettlementReport::getId).toList();
        Map<Long, LocalDateTime> viewedAtByReportId = settlementReportViewRepository.findFirstViewedAts(reportIds)
                .stream()
                .collect(Collectors.toMap(ReportFirstViewedAt::reportId, ReportFirstViewedAt::firstViewedAt));

        return new ReportDeliveryListResponse(reports.stream()
                .map(report -> {
                    CycleRecognizedPeriod recognized = periodByCycleId.get(report.getCycle().getId());
                    ReportResponse.Period period = recognized == null
                            ? null
                            : ReportResponse.Period.builder()
                                    .startDate(recognized.firstDate())
                                    .endDate(recognized.lastDate())
                                    .build();
                    return ReportDeliveryListResponse.Item.of(report, settlementMonth(recognized, report.getCycle()),
                            period, viewedAtByReportId.get(report.getId()));
                })
                .toList());
    }

    // 정산 월: 사이클 인정 회차가 시작된 달. 사이클은 직전 정산 순간 열리므로 시작 시각은 앞 달 말일일 수 있어
    // 첫 인정 회차를 우선하고, 인정 회차가 없을 때만 사이클 시작월로 대신한다.
    private static YearMonth settlementMonth(CycleRecognizedPeriod recognized, Cycle cycle) {
        return recognized != null
                ? YearMonth.from(recognized.firstDate())
                : YearMonth.from(cycle.getStartedAt());
    }

    /***
     * 함수 기능: 정산 리포트의 요약 · 진도를 조회한다.
     * @param teacherId 로그인한 선생님 (= users.id)
     * @param reportId 정산 리포트 ID
     * @return 리포트 조회 응답
     * @throws ReportException 리포트가 없거나 다른 선생님 과외의 리포트면 REPORT404_1
     */
    public ReportResponse get(Long teacherId, Long reportId) {
        SettlementReport report = findOwned(teacherId, reportId);
        // 프론트가 [카톡으로 보내기]에서 공유 정보 생성(POST /shares)의 받는 사람으로 쓴다.
        List<ParentResponse> parents = participantRepository
                .findShareableParents(List.of(report.getTutoring().getId())).stream()
                .map(ParentResponse::from)
                .toList();
        return toResponse(report, parents);
    }

    // 리포트와 과외를 함께 가져와 선생님을 확인한다. 남의 리포트도 '없음'으로 응답한다.
    private SettlementReport findOwned(Long teacherId, Long reportId) {
        return settlementReportRepository.findWithTutoringById(reportId)
                .filter(found -> found.getTutoring().getTeacher().getId().equals(teacherId))
                .orElseThrow(() -> new ReportException(ReportErrorCode.REPORT_NOT_FOUND));
    }

    /***
     * 함수 기능: 리포트를 조회 응답으로 바꾼다. 선생님 조회와 학부모 링크 조회가 같이 쓴다.
     *          기간은 리포트에 저장하지 않고 사이클 인정 회차의 첫 · 마지막 날짜로 구한다.
     *          리포트는 정산 회차를 채운 사이클에만 생기므로 인정 회차가 반드시 있다.
     * @param report  과외를 함께 조회한 리포트
     * @param parents 카톡 공유를 받을 수 있는 학부모 (학부모 링크 화면은 빈 목록)
     * @return 요약 · 기간 · 진도(표시 순서) · 이해도 수준 · 받는 사람
     */
    ReportResponse toResponse(SettlementReport report, List<ParentResponse> parents) {
        Long cycleId = report.getCycle().getId();
        ReportResponse.Period period = ReportResponse.Period.builder()
                .startDate(sessionRepository.findFirstRecognizedDate(cycleId)
                        .orElseThrow(() -> new IllegalStateException("사이클에 인정 회차가 없습니다. cycleId=" + cycleId)))
                .endDate(sessionRepository.findLastRecognizedDate(cycleId)
                        .orElseThrow(() -> new IllegalStateException("사이클에 인정 회차가 없습니다. cycleId=" + cycleId)))
                .build();

        return ReportResponse.of(report,
                settlementReportProgressRepository.findAllByReportIdOrderBySortOrder(report.getId()),
                period, parents);
    }
}
