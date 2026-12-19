package com.sudam.domain.curriculum.service;

import com.sudam.domain.user.enums.Subject;
import com.sudam.global.ai.AiTextGuard;

import java.util.ArrayList;
import java.util.List;

/**
 * 커리큘럼 AI 초안 서버 검사 (기획 'AI 프롬프트 기준'). 플랫폼 이름 · 이모지와 허용 목록 밖 교재를 본다.
 * {@link com.sudam.global.ai.AiRetry}가 어긋나면 한 번 다시 만들고, 그래도 어긋나면 {@link #repair}로
 * 금지어를 지우고 목록 밖 교재를 서버 기본표로 바꾼다.
 */
public final class CurriculumDraftCheck {

    private CurriculumDraftCheck() {
    }

    /***
     * 함수 기능: 단계 이름 · 내용 · 진도와 교재의 금지어, 교재가 허용 목록 안인지 검사한다.
     * @return 문제 목록 (비면 통과). 다시 만들 때 프롬프트에 그대로 알려 준다
     */
    public static List<String> problems(CurriculumDraft draft, Subject subject, CurriculumPlan plan,
                                        CurriculumReferenceCatalog catalog) {
        List<String> problems = new ArrayList<>();
        for (int i = 0; i < draft.stages().size(); i++) {
            CurriculumDraft.Stage stage = draft.stages().get(i);
            String label = (i + 1) + "단계";
            problems.addAll(AiTextGuard.problems(label + " 이름", stage.name()));
            problems.addAll(AiTextGuard.problems(label + " 내용", stage.content()));
            problems.addAll(AiTextGuard.problems(label + " 진도", stage.progressText()));
        }
        for (String textbook : textbooks(draft)) {
            problems.addAll(AiTextGuard.problems("교재", textbook));
            if (!catalog.isAllowedTextbook(subject, textbook, plan.defaultTextbooks())) {
                problems.add("교재 '" + textbook + "'는 교재 후보 · 기본표에 없음");
            }
        }
        return problems;
    }

    /***
     * 함수 기능: 금지어를 지우고, 허용 목록 밖 교재는 서버 기본표 교재로 바꾼다 (주교재는 겹치지 않게).
     */
    public static CurriculumDraft repair(CurriculumDraft draft, Subject subject, CurriculumPlan plan,
                                         CurriculumReferenceCatalog catalog) {
        List<CurriculumDraft.Stage> stages = draft.stages().stream()
                .map(stage -> new CurriculumDraft.Stage(keep(stage.name()), keep(stage.content()),
                        stage.progressText() == null ? null : AiTextGuard.strip(stage.progressText())))
                .toList();

        CurriculumPlan.Textbooks defaults = plan.defaultTextbooks();
        List<String> mains = new ArrayList<>();
        for (String main : draft.mainTextbooks()) {
            String cleaned = AiTextGuard.strip(main);
            if (catalog.isAllowedTextbook(subject, cleaned, defaults) && !mains.contains(cleaned)) {
                mains.add(cleaned);
            }
        }
        for (String fallback : defaults.mainCandidates()) {
            if (mains.size() < draft.mainTextbooks().size() && !mains.contains(fallback)) {
                mains.add(fallback);
            }
        }
        String sub = AiTextGuard.strip(draft.subTextbook());
        if (!catalog.isAllowedTextbook(subject, sub, defaults)) {
            sub = defaults.sub();
        }
        return new CurriculumDraft(stages, mains, sub);
    }

    // 이름 · 내용은 비면 안 되므로, 지워서 비면 원문을 둔다.
    private static String keep(String text) {
        String stripped = AiTextGuard.strip(text);
        return stripped == null || stripped.isEmpty() ? text : stripped;
    }

    private static List<String> textbooks(CurriculumDraft draft) {
        List<String> all = new ArrayList<>(draft.mainTextbooks());
        all.add(draft.subTextbook());
        return all;
    }
}
