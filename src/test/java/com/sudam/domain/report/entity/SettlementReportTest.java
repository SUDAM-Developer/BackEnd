package com.sudam.domain.report.entity;

import com.sudam.domain.record.enums.Understanding;
import com.sudam.domain.report.enums.AiStatus;
import com.sudam.domain.report.enums.CommentSource;
import com.sudam.domain.report.enums.DeliveryMethod;
import com.sudam.domain.report.enums.ReportStatus;
import com.sudam.global.exception.ProjectException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("SettlementReport 이해도 수준 · 코멘트 확인 · 발송 · AI 초안 상태 변경")
class SettlementReportTest {

    private static final LocalDateTime REVIEWED_AT = LocalDateTime.of(2026, 10, 1, 9, 12, 40);
    private static final LocalDateTime SENT_AT = LocalDateTime.of(2026, 10, 1, 9, 20, 0);
    private static final LocalDateTime GENERATED_AT = LocalDateTime.of(2026, 9, 30, 21, 0, 30);

    private SettlementReport report;

    @BeforeEach
    void setUp() {
        report = SettlementReport.builder()
                .completedCount(8).targetCount(8).canceledCount(0)
                .understandingHigh(5).understandingMedium(3).understandingLow(0).build();
    }

    @ParameterizedTest(name = "상 {0} · 중 {1} · 하 {2} → {3}")
    @CsvSource({
            "1, 1, 0, HIGH",     // 평균 2.5 (HIGH 경계)
            "5, 3, 0, HIGH",     // 2.625 (시드 김하린)
            "6, 2, 0, HIGH",     // 2.75 (시드 박지후)
            "4, 5, 0, MEDIUM",   // 2.44… (HIGH 바로 아래)
            "2, 5, 1, MEDIUM",   // 2.125 (시드 윤서아)
            "0, 1, 1, MEDIUM",   // 1.5 (MEDIUM 경계)
            "0, 1, 2, LOW",      // 1.33… (MEDIUM 바로 아래)
            "0, 1, 3, LOW",      // 1.25 (시드 이도윤)
            "0, 0, 4, LOW"       // 1.0
    })
    @DisplayName("이해도 가중평균이 2.5 이상이면 HIGH, 1.5 이상이면 MEDIUM, 그 아래는 LOW다")
    void 이해도_수준(int high, int medium, int low, Understanding expected) {
        // given
        SettlementReport counted = SettlementReport.builder()
                .completedCount(8).targetCount(8).canceledCount(0)
                .understandingHigh(high).understandingMedium(medium).understandingLow(low).build();

        // when & then
        assertThat(counted.understandingLevel()).contains(expected);
    }

    @Test
    @DisplayName("이해도 기록이 하나도 없으면 이해도 수준은 빈 값이다")
    void 이해도_기록_없음() {
        // given
        SettlementReport empty = SettlementReport.builder()
                .completedCount(8).targetCount(8).canceledCount(0)
                .understandingHigh(0).understandingMedium(0).understandingLow(0).build();

        // when & then
        assertThat(empty.understandingLevel()).isEmpty();
    }

    @Test
    @DisplayName("AI 초안을 넣으면 출처가 AI_DRAFT이고 확인 전 상태다")
    void AI_초안_저장() {
        // when
        report.applyAiDraft("9월에는 장문 독해에서 큰 변화가 있었습니다.", List.of(), null);

        // then
        assertThat(report.getComment()).isEqualTo("9월에는 장문 독해에서 큰 변화가 있었습니다.");
        assertThat(report.getCommentSource()).isEqualTo(CommentSource.AI_DRAFT);
        assertThat(report.isCommentReviewed()).isFalse();
    }

    @Test
    @DisplayName("선생님이 AI 초안을 고쳐 저장하면 출처가 AI_EDITED로 바뀌고 확인 시각이 남는다")
    void 코멘트_확인() {
        // given
        report.applyAiDraft("AI 초안", List.of(), null);

        // when
        report.reviewComment("선생님이 고친 코멘트", REVIEWED_AT);

        // then
        assertThat(report.getComment()).isEqualTo("선생님이 고친 코멘트");
        assertThat(report.getCommentSource()).isEqualTo(CommentSource.AI_EDITED);
        assertThat(report.getCommentReviewedAt()).isEqualTo(REVIEWED_AT);
        assertThat(report.isCommentReviewed()).isTrue();
    }

    @Test
    @DisplayName("발송한 리포트의 코멘트를 고치면 REPORT409_1 예외가 발생한다")
    void 발송_후_코멘트_수정_거절() {
        // given
        report.reviewComment("확인한 코멘트", REVIEWED_AT);
        report.markSent(SENT_AT);

        // when & then
        assertThatThrownBy(() -> report.reviewComment("다시 고친 코멘트", SENT_AT.plusMinutes(1)))
                .isInstanceOf(ProjectException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo("REPORT409_1");
        assertThat(report.getComment()).isEqualTo("확인한 코멘트");
    }

    @Test
    @DisplayName("코멘트를 확인하지 않은 리포트를 발송하면 REPORT409_2 예외가 발생한다")
    void 미확인_발송_거절() {
        // given
        report.applyAiDraft("AI 초안", List.of(), null);

        // when & then
        assertThatThrownBy(() -> report.markSent(SENT_AT))
                .isInstanceOf(ProjectException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo("REPORT409_2");
        assertThat(report.getStatus()).isEqualTo(ReportStatus.GENERATED);
    }

    @Test
    @DisplayName("코멘트를 확인한 리포트를 발송하면 SENT가 되고 발송 시각 · 카카오 공유가 남는다")
    void 발송_성공() {
        // given
        report.reviewComment("확인한 코멘트", REVIEWED_AT);

        // when
        report.markSent(SENT_AT);

        // then
        assertThat(report.getStatus()).isEqualTo(ReportStatus.SENT);
        assertThat(report.getSentAt()).isEqualTo(SENT_AT);
        assertThat(report.getDeliveryMethod()).isEqualTo(DeliveryMethod.KAKAO_SHARE);
    }

    @Test
    @DisplayName("이미 발송한 리포트를 다시 발송하면 처음 발송 시각을 유지한다")
    void 재발송은_첫_시각_유지() {
        // given
        report.reviewComment("확인한 코멘트", REVIEWED_AT);
        report.markSent(SENT_AT);

        // when
        report.markSent(SENT_AT.plusHours(1));

        // then
        assertThat(report.getStatus()).isEqualTo(ReportStatus.SENT);
        assertThat(report.getSentAt()).isEqualTo(SENT_AT);
    }

    @Test
    @DisplayName("AI 초안을 넣으면 코멘트 · 원본 · 부드럽게 바꾼 문장 · 생성 시각이 남고 DONE · 확인 해제 상태가 된다")
    void AI_초안_적용() {
        // given
        report.reviewComment("선생님이 먼저 확인한 코멘트", REVIEWED_AT);
        List<SoftenedSentence> softened = List.of(new SoftenedSentence("숙제를 대충 해 옴", "숙제도 처음보다 꾸준해졌습니다."));

        // when
        report.applyAiDraft("새 초안", softened, GENERATED_AT);

        // then
        assertThat(report.getComment()).isEqualTo("새 초안");
        assertThat(report.getAiDraftComment()).isEqualTo("새 초안");
        assertThat(report.getAiSoftenedSentences()).isEqualTo(softened);
        assertThat(report.getAiGeneratedAt()).isEqualTo(GENERATED_AT);
        assertThat(report.getAiStatus()).isEqualTo(AiStatus.DONE);
        assertThat(report.getCommentSource()).isEqualTo(CommentSource.AI_DRAFT);
        assertThat(report.isCommentReviewed()).isFalse();
    }

    @Test
    @DisplayName("발송한 리포트에 AI 초안을 넣으면 REPORT409_1 예외가 발생하고 코멘트는 그대로다")
    void 발송_후_AI_초안_거절() {
        // given
        report.reviewComment("보낸 코멘트", REVIEWED_AT);
        report.markSent(SENT_AT);

        // when & then
        assertThatThrownBy(() -> report.applyAiDraft("새 초안", List.of(), GENERATED_AT))
                .isInstanceOf(ProjectException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo("REPORT409_1");
        assertThat(report.getComment()).isEqualTo("보낸 코멘트");
    }

    @Test
    @DisplayName("새 리포트(PENDING · 코멘트 없음)는 자동 생성 결과를 기다린다")
    void 자동_생성_대기() {
        // when & then
        assertThat(report.getAiStatus()).isEqualTo(AiStatus.PENDING);
        assertThat(report.isAwaitingAutoDraft()).isTrue();
    }

    @Test
    @DisplayName("생성을 기다리는 동안 선생님이 코멘트를 저장했으면 자동 생성 결과를 받지 않는다")
    void 선생님_코멘트가_있으면_자동_생성_안_받음() {
        // given
        report.reviewComment("선생님이 직접 쓴 코멘트", REVIEWED_AT);

        // when & then
        assertThat(report.isAwaitingAutoDraft()).isFalse();
    }

    @Test
    @DisplayName("이미 초안이 있으면(시드 등 DONE) 자동 생성 결과를 받지 않는다")
    void 초안이_있으면_자동_생성_안_받음() {
        // given
        report.applyAiDraft("시드 초안", List.of(), null);

        // when & then
        assertThat(report.isAwaitingAutoDraft()).isFalse();
    }

    @ParameterizedTest(name = "마지막 변경 {0}초 뒤 → {1}")
    @CsvSource({
            "59, PENDING",
            "61, FAILED"
    })
    @DisplayName("마지막 변경에서 1분이 지난 PENDING은 화면에 FAILED로 보인다")
    void 멈춘_생성(int secondsLater, AiStatus expected) {
        // given
        ReflectionTestUtils.setField(report, "updatedAt", GENERATED_AT);

        // when & then
        assertThat(report.aiStatusAt(GENERATED_AT.plusSeconds(secondsLater))).isEqualTo(expected);
        assertThat(report.getAiStatus()).isEqualTo(AiStatus.PENDING);
    }

    @Test
    @DisplayName("초안을 만든 뒤 회차 기록이 바뀌면 초안이 낡은 것으로 본다")
    void 기록_변경_감지() {
        // given
        report.applyAiDraft("초안", List.of(), GENERATED_AT);

        // when & then
        assertThat(report.isDraftOutdated(GENERATED_AT.plusMinutes(1))).isTrue();
        assertThat(report.isDraftOutdated(GENERATED_AT.minusMinutes(1))).isFalse();
    }

    @Test
    @DisplayName("생성 시각을 모르는 초안(시드)은 기록이 바뀌어도 낡은 것으로 보지 않는다")
    void 생성_시각_없으면_기록_변경_안_봄() {
        // given
        report.applyAiDraft("시드 초안", List.of(), null);

        // when & then
        assertThat(report.isDraftOutdated(GENERATED_AT)).isFalse();
    }

    @Test
    @DisplayName("발송한 리포트는 기록이 바뀌어도 낡은 것으로 보지 않는다")
    void 발송_후_기록_변경_안_봄() {
        // given
        report.applyAiDraft("초안", List.of(), GENERATED_AT);
        report.reviewComment("초안", REVIEWED_AT);
        report.markSent(SENT_AT);

        // when & then
        assertThat(report.isDraftOutdated(SENT_AT.plusDays(1))).isFalse();
    }

    @Test
    @DisplayName("AI 초안을 고치지 않고 확인하면 출처가 AI_DRAFT로 남고 확인된다")
    void 초안_그대로_확인() {
        // given
        report.applyAiDraft("AI 초안", List.of(), GENERATED_AT);

        // when
        report.reviewComment("AI 초안", REVIEWED_AT);

        // then
        assertThat(report.getCommentSource()).isEqualTo(CommentSource.AI_DRAFT);
        assertThat(report.isCommentReviewed()).isTrue();
    }

    @Test
    @DisplayName("AI 초안을 고쳤다가 원래대로 되돌려 저장하면 출처가 다시 AI_DRAFT가 된다")
    void 되돌리면_AI_DRAFT() {
        // given
        report.applyAiDraft("AI 초안", List.of(), GENERATED_AT);
        report.reviewComment("선생님이 고친 코멘트", REVIEWED_AT);

        // when
        report.reviewComment("AI 초안", REVIEWED_AT.plusMinutes(1));

        // then
        assertThat(report.getCommentSource()).isEqualTo(CommentSource.AI_DRAFT);
    }

    @Test
    @DisplayName("기록이 바뀌어 확인을 해제하면 코멘트는 그대로이고 다시 확인 전까지 발송하면 REPORT409_2 예외가 발생한다")
    void 확인_해제_후_발송_거절() {
        // given
        report.applyAiDraft("AI 초안", List.of(), GENERATED_AT);
        report.reviewComment("AI 초안", REVIEWED_AT);

        // when
        report.resetReview();

        // then
        assertThat(report.isCommentReviewed()).isFalse();
        assertThat(report.getComment()).isEqualTo("AI 초안");
        assertThatThrownBy(() -> report.markSent(SENT_AT))
                .isInstanceOf(ProjectException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo("REPORT409_2");
    }

    @Test
    @DisplayName("발송한 리포트는 확인을 해제하지 않는다")
    void 발송_후_확인_해제_안_함() {
        // given
        report.reviewComment("보낸 코멘트", REVIEWED_AT);
        report.markSent(SENT_AT);

        // when
        report.resetReview();

        // then
        assertThat(report.isCommentReviewed()).isTrue();
    }
}
