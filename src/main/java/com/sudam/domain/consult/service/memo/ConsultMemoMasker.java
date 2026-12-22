package com.sudam.domain.consult.service.memo;

import com.sudam.global.util.PrivacyMask;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * AI가 뽑은 상담 메모에 남은 개인정보를 서버가 한 번 더 지운다.
 * AI는 이름 · 계좌를 찾아 적기는 잘하지만 본문에서 지우는 것은 자주 놓친다. 그래서 AI가 적은 목록으로 여기서 바꾼다.
 * AI가 목록에도 적지 않은 이름은 지우지 못하므로, 마지막 확인은 메모란에서 선생님이 한다.
 */
final class ConsultMemoMasker {

    private static final String MASK = "***";
    private static final int MIN_LENGTH = 2;
    private static final int MIN_DIGITS = 4;
    private static final int FULL_NAME_LENGTH = 3;
    private static final Comparator<String> LONGEST_FIRST = Comparator.comparingInt(String::length).reversed();

    // AI가 이름 자리에 호칭을 적어도 본문의 화자 표기('선생님: ')가 망가지지 않게 이름으로 보지 않는다.
    private static final Set<String> TITLES = Set.of("학생", "학부모", "선생님", "선생", "쌤", "엄마", "아빠", "어머니", "어머님",
            "아버지", "아버님", "부모님");

    private ConsultMemoMasker() {
    }

    /***
     * 함수 기능: 이름은 역할 이름으로, 지울 정보와 계좌번호 · 전화번호 · 이메일 모양은 ***로 바꾼다.
     * @param namesByRole 역할 이름(학생 · 학부모 · 선생님) → AI가 찾은 이름
     * @param removals AI가 찾은 지울 정보 (주소 · 은행 · 계좌번호 · 카톡 ID 등)
     */
    static String mask(String text, Map<String, List<String>> namesByRole, List<String> removals) {
        // '박서준'(학부모로 잘못 적음)의 '서준'보다 학생으로 적은 '서준'이 먼저 쓰이게, 적힌 이름을 모두 바꾼 뒤 성을 뗀 이름을 바꾼다.
        String masked = replaceNames(text, namesByRole, false);
        masked = replaceNames(masked, namesByRole, true);
        for (String removal : sorted(removals)) {
            // '90' 같은 짧은 숫자를 지우면 성적 · 시간까지 지워진다.
            if (removal.length() >= MIN_DIGITS || !removal.chars().allMatch(Character::isDigit)) {
                masked = masked.replace(removal, MASK);
            }
        }
        return PrivacyMask.contacts(PrivacyMask.accounts(masked));
    }

    private static String replaceNames(String text, Map<String, List<String>> namesByRole, boolean withoutSurname) {
        String masked = text;
        List<String> names = sorted(namesByRole.values().stream().flatMap(Collection::stream).toList());
        for (String name : names) {
            if (TITLES.contains(name) || (withoutSurname && !hasSurname(name))) {
                continue;
            }
            masked = masked.replace(withoutSurname ? name.substring(1) : name, roleOf(name, namesByRole));
        }
        return masked;
    }

    // 세 글자면 성 + 이름으로 본다. '채원이'처럼 조사가 붙은 이름은 '원이'가 '학원이' 같은 말까지 바꿔서 뺀다.
    private static boolean hasSurname(String name) {
        return name.length() == FULL_NAME_LENGTH && !name.endsWith("이");
    }

    private static String roleOf(String name, Map<String, List<String>> namesByRole) {
        return namesByRole.entrySet().stream()
                .filter(entry -> entry.getValue().stream().map(String::strip).anyMatch(name::equals))
                .map(Map.Entry::getKey)
                .findFirst()
                .orElse(MASK);
    }

    // 긴 것부터 바꿔야 '박서준'이 '박학생'으로 남지 않는다. 한 글자는 다른 말까지 바꾸므로 뺀다.
    private static List<String> sorted(List<String> values) {
        Stream<String> stripped = values.stream().map(String::strip).filter(value -> value.length() >= MIN_LENGTH);
        return stripped.distinct().sorted(LONGEST_FIRST).toList();
    }
}
