package com.sudam.domain.intro.service;

import com.sudam.domain.intro.IntroFixtures;
import com.sudam.domain.intro.enums.IntroSectionKey;
import com.sudam.domain.user.enums.Subject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("IntroPrompt 소개서 생성 프롬프트")
class IntroPromptTest {

    @Test
    @DisplayName("system 프롬프트는 JSON 모드에 필요한 'JSON'과 8칸 키를 모두 담는다")
    void system_프롬프트() {
        // when
        String system = IntroPrompt.system();

        // then
        assertThat(system).contains("JSON");
        for (IntroSectionKey key : IntroSectionKey.values()) {
            assertThat(system).contains(key.name());
        }
    }

    @Test
    @DisplayName("user 프롬프트는 칩 코드를 한국어 라벨로, 기타는 직접 쓴 말로 바꾼다")
    void user_프롬프트_라벨() {
        // given (IntroFixtures: 재학 중 · 고등 · 상위권 굳히기 · 기타 '교회 학생부 교사' · 학교 기출 분석 + 기타 '영어 회화' · 내신 대비)
        IntroPromptInput input = new IntroPromptInput(Set.of(Subject.ENGLISH), null, "이화여대 영어교육과",
                IntroFixtures.inputs(), null);

        // when
        String user = IntroPrompt.user(input);

        // then
        assertThat(user).contains("과목: 영어", "이화여대 영어교육과", "재학 중", "고등", "상위권 굳히기",
                "교회 학생부 교사", "학교 기출 분석, 영어 회화", "내신 대비", "한 줄 성과: 없음");
        assertThat(user).doesNotContain("ENROLLED", "EXAM_ANALYSIS", "OTHER");
    }

    @Test
    @DisplayName("직접 입력에 섞인 전화번호 · 이메일은 가린다")
    void 연락처_가림() {
        // given
        IntroPromptInput input = new IntroPromptInput(Set.of(Subject.OTHER), "코딩 010-1234-5678",
                "서울대 a.b+c@mail.co.kr", IntroFixtures.inputs(), "문의 01012345678 로 주세요");

        // when
        String user = IntroPrompt.user(input);

        // then
        assertThat(user).doesNotContain("010-1234-5678", "01012345678", "a.b+c@mail.co.kr");
        assertThat(user).contains("과목: 코딩 ***", "서울대 ***", "문의 *** 로 주세요");
    }
}
