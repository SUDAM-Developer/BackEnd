package com.sudam.global.util;

import java.util.regex.Pattern;

/**
 * AI(외부 LLM)에 보낼 자유 입력에서 개인정보를 가린다. 명세: 연락처 · 실명은 LLM에 보내지 않는다 (11.2.2 · 11.4.1).
 */
public final class PrivacyMask {

    private static final Pattern PHONE = Pattern.compile("\\d{2,3}[-. ]?\\d{3,4}[-. ]?\\d{4}");
    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+");
    // 계좌번호 모양: 숫자가 모두 10자리 이상이고 하이픈으로만 이어진 것. 띄어 쓴 점수 나열(90 85 70 …)은 넣지 않는다.
    private static final Pattern ACCOUNT =
            Pattern.compile("(?<!\\d)(?=(?:\\d-?){10,})\\d{2,6}(?:-?\\d{2,8}){1,3}(?!\\d)");
    private static final String MASK = "***";

    private PrivacyMask() {
    }

    /***
     * 함수 기능: 전화번호 · 이메일 모양을 *** 로 가린다.
     */
    public static String contacts(String text) {
        if (text == null) {
            return null;
        }
        return EMAIL.matcher(PHONE.matcher(text).replaceAll(MASK)).replaceAll(MASK);
    }

    /***
     * 함수 기능: 계좌번호 모양을 *** 로 가린다. 전화번호와 겹쳐 일부만 가려지지 않게 contacts보다 먼저 부른다.
     */
    public static String accounts(String text) {
        return text == null ? null : ACCOUNT.matcher(text).replaceAll(MASK);
    }

    /***
     * 함수 기능: 연락처를 가리고, 이름을 대신할 말로 바꾼다. 세 글자 이상 이름은 성을 뺀 이름('도윤')도 바꾼다.
     * @param name 가릴 이름 (없으면 연락처만 가림)
     * @param replacement 대신할 말 (예: '학생')
     */
    public static String contactsAndName(String text, String name, String replacement) {
        String masked = contacts(text);
        if (masked == null || name == null || name.isBlank()) {
            return masked;
        }
        String fullName = name.strip();
        masked = masked.replace(fullName, replacement);
        if (fullName.length() >= 3) {
            masked = masked.replace(fullName.substring(1), replacement);
        }
        return masked;
    }
}
