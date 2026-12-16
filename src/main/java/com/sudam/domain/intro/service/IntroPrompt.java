package com.sudam.domain.intro.service;

import com.sudam.domain.intro.dto.IntroChoice;
import com.sudam.domain.intro.dto.IntroInputs;
import com.sudam.domain.intro.enums.IntroCurrentStatus;
import com.sudam.domain.intro.enums.IntroExperience;
import com.sudam.domain.intro.enums.IntroFitStudent;
import com.sudam.domain.intro.enums.IntroSectionKey;
import com.sudam.domain.intro.enums.IntroStrength;
import com.sudam.domain.intro.enums.IntroStyle;
import com.sudam.domain.intro.enums.IntroTargetLevel;
import com.sudam.domain.user.enums.Subject;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 소개서 생성 프롬프트 (11.2.2). 선생님 이름 · 전화번호 · 카카오 정보는 넣지 않는다 (명세 '연락처 · 실명은 LLM에 보내지 않음').
 * 직접 입력 칸에 적힌 전화번호 · 이메일 모양은 가린다.
 * 인기 선생님 사례 DB는 기획 정리 중이라 아직 넣지 않는다. 받으면 user 프롬프트 끝에 사례를 붙인다.
 */
public final class IntroPrompt {

    private static final Pattern PHONE = Pattern.compile("\\d{2,3}[-. ]?\\d{3,4}[-. ]?\\d{4}");
    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+");
    private static final String MASK = "***";

    private IntroPrompt() {
    }

    /***
     * 함수 기능: 역할 · 칸 구성 · 금지 규칙 · 출력 JSON 모양을 담은 system 프롬프트를 만든다.
     *          JSON 모드라 'JSON'이라는 단어가 들어 있어야 한다.
     */
    public static String system() {
        String sectionGuide = Arrays.stream(IntroSectionKey.values())
                .map(key -> "- " + key.name() + " (" + key.getTitle() + "): " + contentOf(key))
                .collect(Collectors.joining("\n"));
        return """
                당신은 과외 선생님이 학부모 · 학생에게 보여 줄 첫 과외 소개서를 대신 써 주는 작가입니다.
                선생님이 고른 입력값만 근거로, 아래 8칸을 학부모가 읽기 편한 존댓말로 씁니다.

                칸 구성:
                %s

                규칙:
                - 칸마다 120~280자, 8칸 합계 900~2,300자로 씁니다.
                - 입력에 없는 학력 · 경력 · 성적 · 수상 · 숫자 · 후기는 지어내지 않습니다.
                - 성과를 입력하지 않았으면 PROOF 칸은 선생님이 공부하며 겪은 경험을 담담하게 씁니다. 성과를 지어내지 않습니다.
                - 커리큘럼 · 관리 방식 · 수업 안내는 일반적인 과외 진행 방식으로 구체적으로 쓰되, 확정되지 않은 횟수 · 가격은 쓰지 않습니다.
                - 다른 서비스 · 플랫폼 이름, 연락처, 링크, 이모지는 쓰지 않습니다.
                - 선생님 이름은 쓰지 않습니다. 필요하면 '저'라고 씁니다.

                출력은 JSON 하나만 냅니다. 모양:
                {"sections": {"HEADLINE": "...", "ABOUT": "...", "STYLE": "...", "FIT": "...", "CURRICULUM": "...", "CARE": "...", "PROOF": "...", "GUIDE": "..."}}
                """.formatted(sectionGuide);
    }

    /***
     * 함수 기능: 선생님 입력값을 사람이 읽는 말(칩 라벨)로 바꾼 user 프롬프트를 만든다.
     * @param input 생성 시작 때 복사한 입력값
     */
    public static String user(IntroPromptInput input) {
        IntroInputs inputs = input.inputs();
        String strengths = inputs.strengths().stream()
                .map(choice -> labelOf(choice, IntroPrompt::strengthLabel))
                .collect(Collectors.joining(", "));
        String achievement = input.achievementLine() == null ? "없음" : mask(input.achievementLine());
        return """
                과목: %s
                학교 · 전공: %s
                현재 상황: %s
                가르칠 학생: %s
                잘 맞는 학생: %s
                가르쳐 본 경험: %s
                내 강점: %s
                수업 스타일: %s
                한 줄 성과: %s
                """.formatted(
                subjects(input.subjects(), input.subjectOther()),
                mask(input.schoolMajor()),
                labelOf(inputs.currentStatus(), IntroPrompt::currentStatusLabel),
                labelOf(inputs.targetLevel(), IntroPrompt::targetLevelLabel),
                labelOf(inputs.fitStudent(), IntroPrompt::fitStudentLabel),
                labelOf(inputs.experience(), IntroPrompt::experienceLabel),
                strengths,
                labelOf(inputs.style(), IntroPrompt::styleLabel),
                achievement);
    }

    // 직접 입력한 글에 섞인 전화번호 · 이메일을 가린다.
    static String mask(String text) {
        return EMAIL.matcher(PHONE.matcher(text).replaceAll(MASK)).replaceAll(MASK);
    }

    private static String subjects(Collection<Subject> subjects, String subjectOther) {
        List<String> names = subjects.stream()
                .sorted()
                .map(subject -> subject == Subject.OTHER && subjectOther != null ? mask(subjectOther) : subject.getName())
                .toList();
        return String.join(", ", names);
    }

    // OTHER면 선생님이 직접 쓴 말을, 아니면 칩 라벨을 쓴다.
    private static <E extends Enum<E>> String labelOf(IntroChoice<E> choice, Function<E, String> label) {
        if (choice.other() != null) {
            return mask(choice.other());
        }
        return label.apply(choice.code());
    }

    private static String contentOf(IntroSectionKey key) {
        return switch (key) {
            case HEADLINE -> "과목 · 대상 · 나를 한 줄로";
            case ABOUT -> "학력 · 성적 · 경험";
            case STYLE -> "수업 철학 · 한 번 수업의 흐름";
            case FIT -> "잘 맞는 학생의 학년 · 수준 · 목표";
            case CURRICULUM -> "목표별 진행 순서 · 교재 고르는 법";
            case CARE -> "숙제 · 오답 관리 · 학부모님께 알리는 방법 (고른 강점을 반영)";
            case PROOF -> "성적 변화 · 후기, 처음이면 내 공부 경험";
            case GUIDE -> "수업 형태 · 상담 → 시범 수업 순서 · 자주 묻는 질문";
        };
    }

    private static String currentStatusLabel(IntroCurrentStatus code) {
        return switch (code) {
            case ENROLLED -> "재학 중";
            case ON_LEAVE -> "휴학 중";
            case GRADUATED -> "졸업";
            case OTHER -> "기타";
        };
    }

    private static String targetLevelLabel(IntroTargetLevel code) {
        return switch (code) {
            case ELEMENTARY -> "초등";
            case MIDDLE -> "중등";
            case HIGH -> "고등";
            case OTHER -> "기타";
        };
    }

    private static String fitStudentLabel(IntroFitStudent code) {
        return switch (code) {
            case BASICS -> "기초부터 차근차근";
            case LOWER_TO_MIDDLE -> "중하위권 성적 올리기";
            case TOP_KEEP -> "상위권 굳히기";
            case SCHOOL_EXAM -> "내신 집중";
            case SUNEUNG -> "수능 집중";
            case OTHER -> "기타";
        };
    }

    private static String experienceLabel(IntroExperience code) {
        return switch (code) {
            case NONE -> "과외 경험 없음";
            case MENTORING -> "멘토링";
            case ACADEMY_ASSISTANT -> "학원 조교";
            case ACADEMY_TEACHER -> "학원 강사";
            case OTHER -> "기타";
        };
    }

    private static String strengthLabel(IntroStrength code) {
        return switch (code) {
            case GRADES -> "성적 · 등급";
            case EASY_EXPLAIN -> "개념을 쉽게 설명";
            case EXAM_ANALYSIS -> "학교 기출 분석";
            case HOMEWORK_CARE -> "숙제 · 오답 관리";
            case DIAGNOSIS -> "진단 후 맞춤 진도";
            case OWN_STRUGGLE -> "나도 어려웠던 경험을 나눔";
            case OTHER -> "기타";
        };
    }

    private static String styleLabel(IntroStyle code) {
        return switch (code) {
            case CONCEPT -> "개념 위주";
            case PROBLEM -> "문제풀이 위주";
            case SCHOOL_EXAM -> "내신 대비";
            case SUNEUNG -> "수능 대비";
            case OTHER -> "기타";
        };
    }
}
