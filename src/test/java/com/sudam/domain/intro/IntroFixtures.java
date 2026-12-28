package com.sudam.domain.intro;

import com.sudam.domain.intro.dto.IntroChoice;
import com.sudam.domain.intro.dto.IntroInputs;
import com.sudam.domain.intro.entity.TeacherIntro;
import com.sudam.domain.intro.entity.TeacherIntroSection;
import com.sudam.domain.intro.enums.IntroAiStatus;
import com.sudam.domain.intro.enums.IntroCurrentStatus;
import com.sudam.domain.intro.enums.IntroExperience;
import com.sudam.domain.intro.enums.IntroFillStatus;
import com.sudam.domain.intro.enums.IntroFitStudent;
import com.sudam.domain.intro.enums.IntroSectionKey;
import com.sudam.domain.intro.enums.IntroStrength;
import com.sudam.domain.intro.enums.IntroStyle;
import com.sudam.domain.intro.enums.IntroTargetLevel;
import com.sudam.domain.user.entity.TeacherProfile;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 소개서 테스트용 값. 생성 상태 · 진단 시각은 AI 생성 작업이 채우는 값이라 리플렉션으로 넣는다.
 */
public final class IntroFixtures {

    private IntroFixtures() {
    }

    public static IntroInputs inputs() {
        return new IntroInputs(
                new IntroChoice<>(IntroCurrentStatus.ENROLLED, null),
                List.of(new IntroChoice<>(IntroTargetLevel.HIGH, null)),
                List.of(new IntroChoice<>(IntroFitStudent.TOP_KEEP, null)),
                new IntroChoice<>(IntroExperience.OTHER, "교회 학생부 교사"),
                List.of(new IntroChoice<>(IntroStrength.EXAM_ANALYSIS, null),
                        new IntroChoice<>(IntroStrength.OTHER, "영어 회화")),
                new IntroChoice<>(IntroStyle.SCHOOL_EXAM, null));
    }

    public static TeacherIntro intro(TeacherProfile teacher) {
        return TeacherIntro.create(teacher, "이화여대 영어교육과", inputs(), null);
    }

    /***
     * 함수 기능: 진단을 마친 소개서에 주어진 칸을 붙인다. 본문은 '<칸 키> 본문'이다.
     */
    public static TeacherIntro diagnosed(TeacherProfile teacher, IntroSectionKey... keys) {
        TeacherIntro intro = intro(teacher);
        ReflectionTestUtils.setField(intro, "aiStatus", IntroAiStatus.DONE);
        ReflectionTestUtils.setField(intro, "diagnosedAt", LocalDateTime.of(2026, 12, 14, 10, 0));
        for (IntroSectionKey key : keys) {
            intro.getSections().add(TeacherIntroSection.draft(intro, key, key.name() + " 본문",
                    IntroFillStatus.FILLED));
        }
        return intro;
    }

    public static TeacherIntro diagnosedAll(TeacherProfile teacher) {
        return diagnosed(teacher, IntroSectionKey.values());
    }
}
