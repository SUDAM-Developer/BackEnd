package com.sudam.domain.report.service.draft;

import com.sudam.domain.record.enums.HomeworkResult;
import com.sudam.domain.record.enums.Understanding;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ReportCommentPrompt 리포트 코멘트 프롬프트")
class ReportCommentPromptTest {

    private static final String MEMO = "지후가 관계사에서 자주 틀림 010-1234-5678\n다음엔 복습";

    private final ReportCommentInput input = ReportCommentInput.builder()
            .studentName("박지후")
            .subjectName("영어")
            .completedCount(8).targetCount(8).canceledCount(1)
            .homeworkRate(88).prevHomeworkRate(75)
            .understandingLevel(Understanding.HIGH)
            .lessons(List.of(
                    new ReportCommentInput.Lesson(LocalDate.of(2026, 9, 16), Understanding.MEDIUM, null, MEMO),
                    new ReportCommentInput.Lesson(LocalDate.of(2026, 9, 18), Understanding.HIGH,
                            HomeworkResult.DONE, null)))
            .progress(List.of(new ReportCommentInput.Progress("Reading Expert 1", "2강", "5강")))
            .previousComment("박지후 학생은 8월에 단어 시험을 꾸준히 봤습니다.")
            .build();

    @Test
    @DisplayName("user 프롬프트에 학생 이름 · 전화번호가 없고, 메모 속 이름은 '학생'으로 번호는 ***로 바뀐다")
    void 이름_연락처_가림() {
        // when
        String user = ReportCommentPrompt.user(input);

        // then
        assertThat(user).doesNotContain("박지후", "지후", "010-1234-5678");
        assertThat(user).contains("학생가 관계사에서 자주 틀림 ***");
        assertThat(user).contains("학생 학생은 8월에 단어 시험을 꾸준히 봤습니다.");
    }

    @Test
    @DisplayName("관찰 메모는 한 줄로 펴 따옴표로 감싸 [자료] 블록 안에만 들어간다")
    void 메모는_자료_블록_안() {
        // when
        String user = ReportCommentPrompt.user(input);

        // then
        String quotedMemo = "\"학생가 관계사에서 자주 틀림 *** 다음엔 복습\"";
        assertThat(user).contains("메모: " + quotedMemo);
        assertThat(user.indexOf(quotedMemo))
                .isGreaterThan(user.indexOf("[자료]"))
                .isLessThan(user.indexOf("[자료 끝]"));
    }

    @Test
    @DisplayName("숫자 · 이해도 · 숙제 · 진도는 기록 값 그대로 한국어 표기로 들어간다")
    void 기록_값_그대로() {
        // when
        String user = ReportCommentPrompt.user(input);

        // then
        assertThat(user).contains(
                "과목: 영어",
                "수업: 8회 (정산 단위 8회) · 휴강: 1회",
                "숙제 수행률: 88% (직전 정산 75%)",
                "이해도 평균: 상",
                "- Reading Expert 1: 2강 → 5강",
                "- 9월 18일 · 이해도 상 · 지난 숙제 완료 · 메모: 없음");
    }

    @Test
    @DisplayName("system 프롬프트에는 JSON 모드에 필요한 'JSON'과 출력 모양이 들어 있다")
    void 시스템_프롬프트_JSON() {
        // when
        String system = ReportCommentPrompt.system();

        // then
        assertThat(system).contains("JSON", "\"comment\"", "\"softenedSentences\"");
        // 빈 값을 문장으로 옮기거나 자료에 없는 계획을 지어내지 않게 한다.
        assertThat(system).contains("'기록 없음' · '없음'인 항목", "없으면 계획 문장을 쓰지 않습니다")
                .doesNotContain("이어서 진도를 나갈 예정입니다");
    }
}
