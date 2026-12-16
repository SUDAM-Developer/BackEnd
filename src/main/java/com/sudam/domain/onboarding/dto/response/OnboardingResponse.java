package com.sudam.domain.onboarding.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.sudam.domain.onboarding.enums.OnboardingScreen;
import com.sudam.domain.payment.enums.IntroState;
import com.sudam.domain.user.enums.OnboardingStage;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 첫 과외 준비 상태 (11.1.1 · 11.1.2). 앱을 열 때 · 홈에 올 때 부른다. 잠금은 서버가 판단한다.
 *
 * @param stage      가입 단계. 아직 고르지 않았으면 null
 * @param tabsLocked true면 준비 중 홈(T-29) + 일정 · 학생 · 리포트 · 수입 탭 잠금
 * @param card       첫 과외 준비 카드. 이미 과외 중 · 단계 미선택 · 숨김이면 null
 * @param introCard  준비 중 홈의 '소개서 진단' 카드. 진단했고 아직 전문이 열리지 않았을 때만, 아니면 null
 * @param pass       쓸 수 있는 커리큘럼 이용권 중 만료가 가장 가까운 것. 없으면 null
 */
public record OnboardingResponse(
        OnboardingStage stage,
        boolean tabsLocked,
        Card card,
        IntroCard introCard,
        Pass pass
) {

    /**
     * @param completedCount n/4
     * @param canHide        4/4일 때만 true (✕)
     */
    public record Card(int completedCount, boolean canHide, List<Step> steps) {
    }

    /**
     * @param stepNo    1 소개서 만들기 · 2 학생 정보 넣기 · 3 커리큘럼 받기 · 4 과외 만들기
     * @param highlight 아직 안 한 첫 단계 (파란 테두리)
     * @param subtitle  단계 설명 문구
     * @param target    눌렀을 때 갈 화면
     */
    public record Step(int stepNo, boolean done, boolean highlight, String subtitle, Target target) {
    }

    /**
     * @param consultStudentId ② 단계에서 다시 열 상담 학생. 커리큘럼 작업 전까지 항상 null(응답에서 빠짐)
     */
    public record Target(OnboardingScreen screen,
                         @JsonInclude(JsonInclude.Include.NON_NULL) Long consultStudentId,
                         @JsonInclude(JsonInclude.Include.NON_NULL) Long curriculumId) {

        public static Target of(OnboardingScreen screen) {
            return new Target(screen, null, null);
        }

        public static Target consultStudent(OnboardingScreen screen, Long consultStudentId) {
            return new Target(screen, consultStudentId, null);
        }

        public static Target curriculum(Long curriculumId) {
            return curriculum(OnboardingScreen.CURRICULUM, curriculumId);
        }

        // CURRICULUM(T-27) · TUTORING_FROM_CURRICULUM(과외 만들기 다시 시작, 11.4.3)
        public static Target curriculum(OnboardingScreen screen, Long curriculumId) {
            return new Target(screen, null, curriculumId);
        }
    }

    /**
     * '소개서 진단 결과를 저장해 뒀어요 / 8칸 중 n칸 완성 · 소개서 전문 받기 12,900원'.
     *
     * @param state        DIAGNOSED 진단만 봄 · PENDING 묶음 입금 확인 중('승인 대기' 배지)
     * @param filledCount  입력으로 채운 칸 수 (진단 배지 '작성됨')
     * @param sectionCount 전체 칸 수
     * @param price        소개서 전문(묶음) 가격 (설정값)
     */
    public record IntroCard(IntroState state, int filledCount, int sectionCount, int price) {
    }

    public record Pass(Long passId, LocalDateTime expiresAt) {
    }
}
