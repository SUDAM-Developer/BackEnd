package com.sudam.domain.curriculum.service;

import com.sudam.domain.curriculum.CurriculumFixtures;
import com.sudam.global.util.PrivacyMask;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("CurriculumPrompt 커리큘럼 생성 프롬프트")
class CurriculumPromptTest {

    @Test
    @DisplayName("system 프롬프트는 JSON 모드에 필요한 'JSON'과 단계 수를 담는다")
    void system_프롬프트() {
        // when & then
        assertThat(CurriculumPrompt.system(4)).contains("JSON", "정확히 4개", "mainTextbooks");
    }

    @Test
    @DisplayName("user 프롬프트에는 학생 정보 · 단계 기간 · 교재 예시가 들어가고 학생 이름과 연락처는 없다")
    void 이름_연락처_없음() {
        // given
        CurriculumInput input = CurriculumFixtures.input(
                "박도윤 어머님 010-1234-5678, mom@mail.com. 도윤이가 계산 실수가 많아요");
        CurriculumPlan plan = CurriculumRule.plan(input, 45000);

        // when
        String user = CurriculumPrompt.user(input, plan);

        // then
        assertThat(user).contains("학년: 중2", "과목: 수학", "지금 성적: 중위권", "목표: 내신 대비", "다가오는 시험: 12월 기말고사",
                "총 12주 · 주 2회 · 한 번 90분 · 모두 24회", "1단계 (1~2주, 2주)", "개념원리 중2", "계산 실수가 많아요");
        assertThat(user).doesNotContain("박도윤", "도윤", "010-1234-5678", "mom@mail.com");
        assertThat(user).contains("학생 어머님 ***, ***.");
    }

    @Test
    @DisplayName("메모가 없으면 '없음'")
    void 메모_없음() {
        // given
        CurriculumInput input = CurriculumFixtures.input(null);

        // when & then
        assertThat(CurriculumPrompt.user(input, CurriculumRule.plan(input, 45000))).contains("상담 메모: 없음");
    }

    @Test
    @DisplayName("PrivacyMask는 연락처를 가리고, 세 글자 이름은 성을 뺀 이름도 바꾼다")
    void 가림() {
        // when & then
        assertThat(PrivacyMask.contactsAndName("한서윤 · 서윤이 02-123-4567", "한서윤", "학생"))
                .isEqualTo("학생 · 학생이 ***");
        assertThat(PrivacyMask.contacts(null)).isNull();
        assertThat(PrivacyMask.contactsAndName("메모", null, "학생")).isEqualTo("메모");
    }
}
