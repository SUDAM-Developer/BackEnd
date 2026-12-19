package com.sudam.global.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * AI가 쓴 글에 들어가면 안 되는 말을 찾고 지운다 (기획 'AI 프롬프트 기준').
 * 사례 DB의 출처 플랫폼 이름과 이모지다. 프롬프트로 막지만, 새어 나오면 생성 뒤 검사에서 다시 만들거나 지운다.
 */
public final class AiTextGuard {

    static final List<String> PLATFORMS = List.of("김과외", "숨고", "당근마켓", "당근", "과외왕", "탈잉", "크몽", "클래스101",
            "과외바다");
    private static final Pattern PLATFORM = Pattern.compile(String.join("|", PLATFORMS));
    // 그림 문자 · 기호 영역과 이모지 결합 문자. '→' · '①' · '·'는 이 범위 밖이라 남는다.
    private static final Pattern EMOJI = Pattern.compile(
            "[\\x{1F000}-\\x{1FAFF}\\x{2600}-\\x{27BF}\\x{2B00}-\\x{2BFF}\\x{FE0F}\\x{200D}\\x{20E3}]");

    private AiTextGuard() {
    }

    /***
     * 함수 기능: 글에서 금지된 말(플랫폼 이름 · 이모지)을 찾아 사람이 읽는 문제 목록으로 돌려준다.
     * @param label 어느 칸인지 ('PROOF', '2단계 내용')
     */
    public static List<String> problems(String label, String text) {
        List<String> problems = new ArrayList<>();
        if (text == null) {
            return problems;
        }
        var platform = PLATFORM.matcher(text);
        if (platform.find()) {
            problems.add(label + ": 플랫폼 이름 '" + platform.group() + "'");
        }
        if (EMOJI.matcher(text).find()) {
            problems.add(label + ": 이모지");
        }
        return problems;
    }

    /***
     * 함수 기능: 플랫폼 이름 · 이모지를 지우고 남은 겹친 공백을 정리한다.
     */
    public static String strip(String text) {
        if (text == null) {
            return null;
        }
        String removed = EMOJI.matcher(PLATFORM.matcher(text).replaceAll("")).replaceAll("");
        return removed.replaceAll("[ \t]{2,}", " ").strip();
    }
}
