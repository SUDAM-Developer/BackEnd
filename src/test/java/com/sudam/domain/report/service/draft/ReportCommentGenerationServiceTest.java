package com.sudam.domain.report.service.draft;

import com.sudam.domain.record.enums.Understanding;
import com.sudam.domain.report.dto.response.ReportCommentResponse;
import com.sudam.domain.report.enums.AiStatus;
import com.sudam.domain.report.enums.CommentSource;
import com.sudam.domain.report.service.ReportCommentService;
import com.sudam.global.ai.FakeAiClient;
import com.sudam.global.exception.ProjectException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
@DisplayName("ReportCommentGenerationService 코멘트 초안 생성 흐름")
class ReportCommentGenerationServiceTest {

    private static final Long TEACHER_ID = 1L;
    private static final Long REPORT_ID = 21L;
    private static final String AI_OK = """
            {"comment": "9월에는 장문 독해에서 큰 변화가 있었습니다.",
             "softenedSentences": [{"original": "학생가 관계사에서 자주 틀림", "softened": "관계사 단원에서 실수가 잦았습니다."}]}
            """;
    private static final String AI_BROKEN = "JSON이 아닌 응답";

    @Mock private ReportCommentGenerationStore store;
    @Mock private ReportCommentService reportCommentService;

    private final ReportCommentInput input = ReportCommentInput.builder()
            .studentName("박지후").subjectName("영어")
            .completedCount(8).targetCount(8).canceledCount(0)
            .homeworkRate(88).understandingLevel(Understanding.HIGH)
            .lessons(List.of(new ReportCommentInput.Lesson(LocalDate.of(2026, 9, 16), Understanding.MEDIUM, null,
                    "지후가 관계사에서 자주 틀림")))
            .progress(List.of())
            .build();

    @Test
    @DisplayName("자동 생성이 성공하면 해석한 초안으로 완료하고, AI에는 학생 이름이 나가지 않는다")
    void 자동_생성_성공() {
        // given
        FakeAiClient ai = new FakeAiClient(AI_OK);
        given(store.startAuto(REPORT_ID)).willReturn(Optional.of(input));

        // when
        serviceWith(ai).generateAfterSettlement(REPORT_ID);

        // then
        ArgumentCaptor<ReportCommentDraft> draft = ArgumentCaptor.forClass(ReportCommentDraft.class);
        then(store).should().completeAuto(eq(REPORT_ID), draft.capture());
        assertThat(draft.getValue().comment()).isEqualTo("9월에는 장문 독해에서 큰 변화가 있었습니다.");
        assertThat(draft.getValue().softenedSentences()).hasSize(1);
        then(store).should(never()).failAuto(anyLong());
        assertThat(ai.getLastUserPrompt()).doesNotContain("지후");
    }

    @Test
    @DisplayName("관찰 메모가 하나도 없으면 AI가 부드럽게 바꾼 문장을 내도 빈 목록으로 완료한다")
    void 메모_없으면_부드럽게_바꾼_문장_없음() {
        // given
        ReportCommentInput noMemo = ReportCommentInput.builder()
                .studentName("박지후").subjectName("영어")
                .completedCount(8).targetCount(8).canceledCount(0)
                .lessons(List.of(new ReportCommentInput.Lesson(LocalDate.of(2026, 9, 16), Understanding.MEDIUM, null,
                        null)))
                .progress(List.of(new ReportCommentInput.Progress("리딩튜터", "1강", "3강")))
                .build();
        given(store.startAuto(REPORT_ID)).willReturn(Optional.of(noMemo));

        // when
        serviceWith(new FakeAiClient(AI_OK)).generateAfterSettlement(REPORT_ID);

        // then
        ArgumentCaptor<ReportCommentDraft> draft = ArgumentCaptor.forClass(ReportCommentDraft.class);
        then(store).should().completeAuto(eq(REPORT_ID), draft.capture());
        assertThat(draft.getValue().softenedSentences()).isEmpty();
    }

    @Test
    @DisplayName("자동 생성 중 AI 응답이 깨지면 예외를 던지지 않고 실패(FAILED)로 남긴다")
    void 자동_생성_실패() {
        // given
        given(store.startAuto(REPORT_ID)).willReturn(Optional.of(input));

        // when & then
        assertThatCode(() -> serviceWith(new FakeAiClient(AI_BROKEN)).generateAfterSettlement(REPORT_ID))
                .doesNotThrowAnyException();
        then(store).should().failAuto(REPORT_ID);
        then(store).should(never()).completeAuto(anyLong(), any());
    }

    @Test
    @DisplayName("결과를 기다리는 리포트가 아니면(시드 · 선생님 코멘트 · 발송) AI를 부르지 않는다")
    void 자동_생성_대상_아님() {
        // given
        FakeAiClient ai = new FakeAiClient(AI_OK);
        given(store.startAuto(REPORT_ID)).willReturn(Optional.empty());

        // when
        serviceWith(ai).generateAfterSettlement(REPORT_ID);

        // then
        assertThat(ai.getLastUserPrompt()).isNull();
        then(store).should(never()).completeAuto(anyLong(), any());
        then(store).should(never()).failAuto(anyLong());
    }

    @Test
    @DisplayName("다시 만들기가 성공하면 새 초안으로 완료하고 코멘트 조회 응답을 돌려준다")
    void 다시_만들기_성공() {
        // given
        ReportCommentResponse response = response(AiStatus.DONE);
        given(store.startRegenerate(TEACHER_ID, REPORT_ID)).willReturn(Optional.of(input));
        given(reportCommentService.get(TEACHER_ID, REPORT_ID)).willReturn(response);

        // when
        ReportCommentResponse result = serviceWith(new FakeAiClient(AI_OK)).regenerate(TEACHER_ID, REPORT_ID);

        // then
        assertThat(result).isEqualTo(response);
        then(store).should().completeRegenerate(eq(REPORT_ID), any(ReportCommentDraft.class));
    }

    @Test
    @DisplayName("다시 만들 때 기록이 여전히 부족하면(SKIPPED) AI를 부르지 않고 조회 응답을 돌려준다")
    void 다시_만들기_기록_부족() {
        // given
        FakeAiClient ai = new FakeAiClient(AI_OK);
        ReportCommentResponse response = response(AiStatus.SKIPPED);
        given(store.startRegenerate(TEACHER_ID, REPORT_ID)).willReturn(Optional.empty());
        given(reportCommentService.get(TEACHER_ID, REPORT_ID)).willReturn(response);

        // when
        ReportCommentResponse result = serviceWith(ai).regenerate(TEACHER_ID, REPORT_ID);

        // then
        assertThat(result.aiStatus()).isEqualTo(AiStatus.SKIPPED);
        assertThat(ai.getLastUserPrompt()).isNull();
        then(store).should(never()).completeRegenerate(anyLong(), any());
    }

    @Test
    @DisplayName("다시 만들 때 AI 응답이 깨지면 AI503_1 예외가 발생하고 리포트는 바꾸지 않는다")
    void 다시_만들기_AI_실패() {
        // given
        given(store.startRegenerate(TEACHER_ID, REPORT_ID)).willReturn(Optional.of(input));

        // when & then
        assertThatThrownBy(() -> serviceWith(new FakeAiClient(AI_BROKEN)).regenerate(TEACHER_ID, REPORT_ID))
                .isInstanceOf(ProjectException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo("AI503_1");
        then(store).should(never()).completeRegenerate(anyLong(), any());
    }

    private ReportCommentGenerationService serviceWith(FakeAiClient ai) {
        return new ReportCommentGenerationService(store, ai,
                new ReportCommentDraftParser(JsonMapper.builder().build()), reportCommentService);
    }

    private static ReportCommentResponse response(AiStatus aiStatus) {
        return new ReportCommentResponse("초안", CommentSource.AI_DRAFT, false, aiStatus, List.of(), 1, false);
    }
}
