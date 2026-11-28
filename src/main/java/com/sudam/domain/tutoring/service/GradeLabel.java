package com.sudam.domain.tutoring.service;

import com.sudam.global.util.SchoolYear;

import java.time.LocalDate;

/**
 * 과외에 저장한 학년(gradeLevel · gradeSchoolYear)으로 오늘 기준 학년과 화면 라벨을 만든다.
 * 학생 목록 · 학생 상세 · 초대 페이지가 같은 규칙을 쓰도록 한곳에 둔다.
 */
public final class GradeLabel {

    private static final int OTHER = 0;
    private static final int LAST_ELEMENTARY = 6;
    private static final int LAST_MIDDLE = 9;
    private static final int LAST_HIGH = 12;

    private GradeLabel() {
    }

    /***
     * 함수 기능: 오늘 기준 학년을 구한다. 학년도(3월 시작)가 바뀐 만큼 학년이 오른다.
     * @param gradeLevel 저장한 학년 (1~12, 0 = 기타)
     * @param gradeSchoolYear 학년을 저장한 학년도
     * @param today 기준일
     * @return 현재 학년. 기타(0)는 0 그대로, 고3을 넘기면 13 이상
     */
    public static int currentLevel(int gradeLevel, int gradeSchoolYear, LocalDate today) {
        if (gradeLevel == OTHER) {
            return OTHER;
        }
        return gradeLevel + (SchoolYear.of(today) - gradeSchoolYear);
    }

    /***
     * 함수 기능: 현재 학년을 화면 라벨로 바꾼다 (예: 10 → '고1').
     * @param currentLevel currentLevel()의 결과
     * @param gradeOther 학년 '기타' 직접 입력값
     * @return 초n · 중n · 고n, 고3을 넘기면 '졸업', 기타면 직접 입력값
     */
    public static String label(int currentLevel, String gradeOther) {
        if (currentLevel == OTHER) {
            return gradeOther;
        }
        if (currentLevel <= LAST_ELEMENTARY) {
            return "초" + currentLevel;
        }
        if (currentLevel <= LAST_MIDDLE) {
            return "중" + (currentLevel - LAST_ELEMENTARY);
        }
        if (currentLevel <= LAST_HIGH) {
            return "고" + (currentLevel - LAST_MIDDLE);
        }
        return "졸업";
    }
}
