package com.sudam.domain.curriculum.service;

import com.sudam.domain.curriculum.CurriculumFixtures;
import com.sudam.global.util.PrivacyMask;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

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
    @DisplayName("고른 사례 · 교재 후보 · 1회 수업 구성이 붙고, 다시 만들 때는 앞 초안의 문제를 알려 준다")
    void 참고_사례_교재_후보() {
        // given
        CurriculumInput input = CurriculumFixtures.input(null);
        CurriculumReference reference = CurriculumReference.from(0, List.of("3", "수학", "중·고", "내신 성적 향상",
                "주 2회 90분", "레벨 테스트 → 수준별 진도 → 내신 심화", "교과서 / 단계별 문제집", "명시 없음"));

        // when
        String user = CurriculumPrompt.user(input, CurriculumRule.plan(input, 45000), List.of(reference),
                List.of("쎈", "개념원리"), List.of("교재 'X'는 교재 후보 · 기본표에 없음"));

        // then
        assertThat(user).contains("참고 사례", "사례 1 (수학 · 중·고)", "- 목표: 내신 성적 향상",
                "- 단계 구성: 레벨 테스트 → 수준별 진도 → 내신 심화", "- 사용 교재: 교과서 / 단계별 문제집",
                "교재 후보 (사례 DB에서 많이 쓰인 순): 쎈, 개념원리", "1회 수업 구성: 숙제 확인 10분 · 개념 30분",
                "앞 초안이 아래 기준에 맞지 않았습니다", "- 교재 'X'는 교재 후보 · 기본표에 없음");
        assertThat(user).doesNotContain("- 1회 수업 구성");
    }

    @Test
    @DisplayName("system 프롬프트는 서버 값을 바꾸지 않고, 교재는 후보 · 기본표 안에서만, 내용은 명사형 구로 쓰게 한다")
    void system_기준() {
        // when & then
        assertThat(CurriculumPrompt.system(4)).contains("서버 값입니다", "목록에 없는 교재 이름은 지어내지 않습니다",
                "명사형 짧은 구를 쉼표로 이은 한 줄", "영어는 Unit 단위", "김과외 · 숨고 · 당근", "추천한 교재만");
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
