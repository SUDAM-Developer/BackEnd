package com.sudam.domain.consult.service;

import com.sudam.domain.consult.enums.FrequencyChoice;
import com.sudam.domain.consult.enums.PeriodChoice;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 상담 학생의 기간 · 수업 횟수를 커리큘럼 계산용 숫자로 바꾼다 (11.3.1).
 * 칩은 정해진 값이고, [기타] 입력은 숫자를 읽어 계산한다. 읽지 못하면 3개월(12주) · 주 2회로 계산한다.
 */
public final class ConsultPlanCalculator {

    static final int DEFAULT_WEEKS = 12;
    static final int DEFAULT_LESSONS_PER_WEEK = 2;
    // 너무 긴 기간 · 많은 횟수는 잘못 읽은 것으로 보고 기본값을 쓴다 (2년, 매일).
    static final int MAX_WEEKS = 96;
    static final int MAX_LESSONS_PER_WEEK = 7;

    private static final int WEEKS_PER_MONTH = 4;
    private static final int WEEKS_PER_YEAR = 48;
    private static final Pattern PERIOD = Pattern.compile("(\\d+)\\s*(개월|달|주|년)");
    private static final Pattern NUMBER = Pattern.compile("(\\d+)");

    private ConsultPlanCalculator() {
    }

    /***
     * 함수 기능: 기간을 주 수로 바꾼다. 'n개월'(n달) → n×4, 'n주' → n, 'n년' → n×48.
     * @param choice 기간 칩
     * @param other 기타 입력값 (칩이면 무시)
     * @return 1~96주. 기타를 읽지 못하거나 범위 밖이면 12
     */
    public static int periodWeeks(PeriodChoice choice, String other) {
        if (choice != PeriodChoice.OTHER) {
            return choice.getWeeks();
        }
        Matcher matcher = PERIOD.matcher(other == null ? "" : other);
        if (!matcher.find()) {
            return DEFAULT_WEEKS;
        }
        long count = parse(matcher.group(1));
        long weeks = switch (matcher.group(2)) {
            case "주" -> count;
            case "년" -> count * WEEKS_PER_YEAR;
            default -> count * WEEKS_PER_MONTH;
        };
        return weeks >= 1 && weeks <= MAX_WEEKS ? (int) weeks : DEFAULT_WEEKS;
    }

    /***
     * 함수 기능: 수업 횟수를 주 n회로 바꾼다. 기타는 처음 나오는 숫자를 읽는다 ('주 4회' → 4).
     * @param choice 수업 횟수 칩
     * @param other 기타 입력값 (칩이면 무시)
     * @return 1~7회. 기타를 읽지 못하거나 범위 밖이면 2
     */
    public static int lessonsPerWeek(FrequencyChoice choice, String other) {
        if (choice != FrequencyChoice.OTHER) {
            return choice.getLessonsPerWeek();
        }
        Matcher matcher = NUMBER.matcher(other == null ? "" : other);
        if (!matcher.find()) {
            return DEFAULT_LESSONS_PER_WEEK;
        }
        long count = parse(matcher.group(1));
        return count >= 1 && count <= MAX_LESSONS_PER_WEEK ? (int) count : DEFAULT_LESSONS_PER_WEEK;
    }

    // 아주 긴 숫자는 범위 밖으로 보낸다.
    private static long parse(String digits) {
        return digits.length() > 6 ? Long.MAX_VALUE / WEEKS_PER_YEAR : Long.parseLong(digits);
    }
}
