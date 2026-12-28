package com.sudam.domain.intro.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.sudam.domain.intro.dto.IntroChoice;
import com.sudam.domain.intro.dto.IntroDraftInputs;
import com.sudam.domain.intro.dto.IntroInputs;
import com.sudam.domain.intro.enums.IntroAiStatus;
import com.sudam.domain.intro.enums.IntroCurrentStatus;
import com.sudam.domain.intro.enums.IntroExperience;
import com.sudam.domain.intro.enums.IntroFitStudent;
import com.sudam.domain.intro.enums.IntroFillStatus;
import com.sudam.domain.intro.enums.IntroLengthMode;
import com.sudam.domain.intro.enums.IntroSectionKey;
import com.sudam.domain.intro.enums.IntroStrength;
import com.sudam.domain.intro.enums.IntroStyle;
import com.sudam.domain.intro.enums.IntroTargetLevel;
import com.sudam.domain.payment.enums.IntroState;
import com.sudam.domain.user.enums.Subject;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 소개서 화면 (T-24 입력 · T-30 진단 미리보기 · T-25 전문). status로 화면을 고른다:
 * NONE 진단 전 → 입력, DIAGNOSED · PENDING → 진단 미리보기, UNLOCKED → 전문.
 *
 * @param referenceCount 인기 선생님 소개서 N건. 확정 전이면 null
 * @param subjects       프로필 과목 (머리 카드 'OO대 · 영어 · 고등학생')
 * @param inputs         저장한 입력값. 아직 저장하지 않았으면 null
 * @param draft          작성 중인 입력. 임시 저장이 없으면 null. 있으면 inputs보다 먼저 입력 화면에 채운다
 * @param totalLength    모든 칸 글자 수 합 (진단 '약 n자'). 길이 모드별 글자 수는 sections[].length로 계산한다
 * @param sections       칸 목록 (sortOrder 순). 생성 전이면 빈 배열
 */
public record IntroResponse(
        IntroState status,
        Integer referenceCount,
        TypicalLength typicalLength,
        List<Subject> subjects,
        String subjectOther,
        Inputs inputs,
        Inputs draft,
        IntroAiStatus aiStatus,
        IntroLengthMode lengthMode,
        LocalDateTime copiedAt,
        int totalLength,
        List<Section> sections
) {

    public record TypicalLength(int min, int max) {
    }

    // PUT 본문과 같은 모양. 설정 > 내 과외 소개서에서 다시 만들 때 입력 화면을 채운다.
    // targetLevel · fitStudent는 여러 개 고르기(#231) 전 화면을 위한 첫 번째 값이다. 프론트가 배열로 옮기면 지운다.
    public record Inputs(
            String schoolMajor,
            IntroChoice<IntroCurrentStatus> currentStatus,
            List<IntroChoice<IntroTargetLevel>> targetLevels,
            IntroChoice<IntroTargetLevel> targetLevel,
            List<IntroChoice<IntroFitStudent>> fitStudents,
            IntroChoice<IntroFitStudent> fitStudent,
            IntroChoice<IntroExperience> experience,
            List<IntroChoice<IntroStrength>> strengths,
            IntroChoice<IntroStyle> style,
            String achievementLine
    ) {

        public static Inputs of(String schoolMajor, IntroInputs inputs, String achievementLine) {
            return new Inputs(schoolMajor, inputs.currentStatus(),
                    inputs.targetLevels(), first(inputs.targetLevels()),
                    inputs.fitStudents(), first(inputs.fitStudents()),
                    inputs.experience(), inputs.strengths(), inputs.style(), achievementLine);
        }

        public static Inputs from(IntroDraftInputs draft) {
            return new Inputs(draft.schoolMajor(), draft.currentStatus(),
                    draft.targetLevels(), first(draft.targetLevels()),
                    draft.fitStudents(), first(draft.fitStudents()),
                    draft.experience(), draft.strengths(), draft.style(), draft.achievementLine());
        }

        private static <E extends Enum<E>> IntroChoice<E> first(List<IntroChoice<E>> choices) {
            return choices.isEmpty() ? null : choices.getFirst();
        }
    }

    /**
     * @param core         짧게(SHORT)에서도 보이는 칸인지
     * @param usagePercent 인기 선생님 소개서 중 이 칸을 쓴 비율 (설정값). 설정이 없으면 null이고 화면이 그 줄을 숨긴다
     * @param isLocked     결제 승인 전 공개 칸이 아닌 칸 (블러 + '결제하면 열려요')
     * @param body         결제 승인 전에는 공개 칸(관리 방식) 하나만 담고 나머지는 null (11.2.3)
     * @param length       본문 글자 수. 잠긴 칸도 내려 미리보기 글자 수를 보여 준다
     */
    public record Section(
            IntroSectionKey sectionKey,
            int sortOrder,
            String title,
            boolean core,
            Integer usagePercent,
            IntroFillStatus fillStatus,
            @JsonProperty("isAiDraft") boolean isAiDraft,
            @JsonProperty("isLocked") boolean isLocked,
            String body,
            int length
    ) {
    }
}
