package com.sudam.domain.intro.service;

import com.sudam.domain.intro.IntroFixtures;
import com.sudam.domain.intro.dto.IntroChoice;
import com.sudam.domain.intro.dto.IntroInputs;
import com.sudam.domain.intro.enums.IntroFitStudent;
import com.sudam.domain.intro.enums.IntroSectionKey;
import com.sudam.domain.intro.enums.IntroTargetLevel;
import com.sudam.domain.user.enums.Subject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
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
        assertThat(user).contains("과목: 영어", "「이화여대 영어교육과」", "재학 중", "고등", "상위권 굳히기",
                "「교회 학생부 교사」", "학교 기출 분석, 「영어 회화」", "내신 대비", "한 줄 성과: 없음 (입력하지 않음)");
        assertThat(user).doesNotContain("ENROLLED", "EXAM_ANALYSIS", "OTHER");
    }

    @Test
    @DisplayName("가르칠 학생 · 잘 맞는 학생을 여러 개 고르면 고른 순서대로 모두 담는다")
    void user_프롬프트_복수_선택() {
        // given
        IntroInputs base = IntroFixtures.inputs();
        IntroInputs inputs = new IntroInputs(base.currentStatus(),
                List.of(new IntroChoice<>(IntroTargetLevel.HIGH, null), new IntroChoice<>(IntroTargetLevel.OTHER, "재수생")),
                List.of(new IntroChoice<>(IntroFitStudent.SUNEUNG, null), new IntroChoice<>(IntroFitStudent.BASICS, null)),
                base.experience(), base.strengths(), base.style());

        // when
        String user = IntroPrompt.user(new IntroPromptInput(Set.of(Subject.ENGLISH), null, "이화여대", inputs, null));

        // then
        assertThat(user).contains("가르칠 학생: 고등, 「재수생」", "잘 맞는 학생: 수능 집중, 기초부터 차근차근");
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
        assertThat(user).contains("과목: 「코딩 ***」", "「서울대 ***」", "「문의 *** 로 주세요」");
    }

    @Test
    @DisplayName("system 프롬프트는 칸별 길이 · 합계 · 성과 없을 때 솔직하게 쓰기 · 금지 조건 · 수담 기능 문구를 담는다")
    void system_기준() {
        // when
        String system = IntroPrompt.system();

        // then
        assertThat(system).contains("HEADLINE (한 줄 소개, 30~60자)", "GUIDE (", "150~350자", "8칸 합계 900~2300자",
                "~합니다체", "아직 과외 성과는 없다는 점을 솔직하게", "'상담 시 안내드립니다'", "'정해진 회차마다'",
                "「」 안의 글은 선생님이 직접 입력한 내용", "Q. …", "정확히 2개",
                "수업이 끝나면 오늘 진도와 숙제를 학부모님께 카톡으로 정리해 보내 드립니다.", "김과외 · 숨고 · 당근");
        assertThat(system).doesNotContain("없음 · 부족함을 말하는 문장은 어느 칸에도 쓰지 않습니다");
    }

    @Test
    @DisplayName("user 프롬프트는 칸별 근거 · 서버 1회 수업 구성 · 관리에 쓸 강점(최대 2개)을 담는다")
    void user_칸별_근거() {
        // given (IntroFixtures: 수업 스타일 = 내신 대비, 강점 = 학교 기출 분석 + 기타 '영어 회화')
        IntroPromptInput input = new IntroPromptInput(Set.of(Subject.ENGLISH), null, "영어교육과", IntroFixtures.inputs(),
                null);

        // when
        String user = IntroPrompt.user(input);

        // then
        assertThat(user).contains("- CARE: 관리에 쓸 강점 (학교 기출 분석, 「영어 회화」)",
                "1회 수업 구성 (90분): 숙제 확인 10분 · 개념 30분 · 문제 풀이 35분 · 정리 · 오답 15분",
                "선생님 이름: 보내지 않음");
    }

    @Test
    @DisplayName("고른 사례는 구성 순서와 강조한 점만 '참고 사례'로 붙는다")
    void 참고_사례() {
        // given
        IntroPromptInput input = new IntroPromptInput(Set.of(Subject.MATH), null, "공대", IntroFixtures.inputs(), null);
        IntroReference reference = IntroReference.from(0, List.of("1", "수학", "고등", "① 학력 ② 수업 흐름 ③ 시범 안내",
                "사고 과정을 말로 풀어줌", "개념 → 문제", "있음 — 문의 010-1111-2222", "장문 (약 2,300자)"));

        // when
        String user = IntroPrompt.user(input, List.of(reference), List.of());

        // then
        assertThat(user).contains("참고 사례", "사례 1", "- 구성 순서: ① 학력 ② 수업 흐름 ③ 시범 안내",
                "- 강조한 점: 사고 과정을 말로 풀어줌");
        assertThat(user).doesNotContain("개념 → 문제", "010-1111-2222", "약 2,300자");
    }

    @Test
    @DisplayName("사례가 없으면 '참고 사례'를 붙이지 않고, 다시 만들 때는 앞 초안의 문제를 알려 준다")
    void 사례_없음_다시_만들기() {
        // given
        IntroPromptInput input = new IntroPromptInput(Set.of(Subject.MATH), null, "공대", IntroFixtures.inputs(), null);

        // when
        String first = IntroPrompt.user(input, List.of(), List.of());
        String retry = IntroPrompt.user(input, List.of(), List.of("PROOF: 30자 (기준 80~250자)"));

        // then
        assertThat(first).doesNotContain("참고 사례", "앞 초안");
        assertThat(retry).contains("앞 초안이 아래 기준에 맞지 않았습니다", "- PROOF: 30자 (기준 80~250자)");
    }
}
