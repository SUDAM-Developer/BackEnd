package com.sudam.domain.intro.service;

import com.sudam.domain.intro.entity.TeacherIntro;
import com.sudam.domain.intro.enums.IntroSectionKey;
import com.sudam.domain.intro.exception.IntroException;
import com.sudam.domain.intro.exception.code.IntroErrorCode;
import com.sudam.domain.intro.repository.TeacherIntroRepository;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.repository.TeacherProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Map;

/**
 * 소개서 생성의 DB 단계 (시작 · 끝 · 실패). 각각 짧은 트랜잭션이다.
 * AI 호출은 이 사이에 트랜잭션 밖에서 한다 — {@link IntroGenerationService}. 같은 클래스 안에서 부르면
 * {@code @Transactional}이 적용되지 않아서 빈을 나눴다.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class IntroGenerationStore {

    private final TeacherIntroRepository introRepository;
    private final TeacherProfileRepository teacherProfileRepository;
    private final Clock clock;

    /***
     * 함수 기능: 소개서를 잠그고 생성 중(PENDING)으로 바꾼 뒤 프롬프트 재료를 복사해 돌려준다.
     * @param teacherId 로그인한 선생님 (= users.id)
     * @throws IntroException 프로필 없음(404_3) · 입력 없음(404_1) · 이미 생성 중(409_1)
     */
    public IntroPromptInput start(Long teacherId) {
        TeacherProfile teacher = teacherProfileRepository.findById(teacherId)
                .orElseThrow(() -> new IntroException(IntroErrorCode.TEACHER_PROFILE_NOT_FOUND));
        TeacherIntro intro = introRepository.findByTeacherIdForUpdate(teacherId)
                .orElseThrow(() -> new IntroException(IntroErrorCode.INTRO_NOT_FOUND));
        if (intro.isGenerating(LocalDateTime.now(clock))) {
            throw new IntroException(IntroErrorCode.INTRO_GENERATING);
        }
        intro.startGeneration();
        return new IntroPromptInput(teacher.getSubjects(), teacher.getSubjectOther(), intro.getSchoolMajor(),
                intro.getInputs(), intro.getAchievementLine());
    }

    /***
     * 함수 기능: 만든 8칸을 저장하고 완료(DONE)로 바꾼다. 처음이면 진단 시각도 남긴다.
     *          그사이 탈퇴해 소개서가 없으면 아무것도 하지 않는다.
     * @param bodies 칸별 본문 (8칸)
     */
    public void complete(Long teacherId, Map<IntroSectionKey, String> bodies) {
        introRepository.findByTeacherIdForUpdate(teacherId).ifPresent(intro -> intro.completeGeneration(
                bodies, IntroFillRule.of(intro.getAchievementLine()), LocalDateTime.now(clock)));
    }

    /***
     * 함수 기능: 실패(FAILED)로 바꾼다. 입력값과 이전 칸은 그대로 둔다.
     */
    public void fail(Long teacherId) {
        introRepository.findByTeacherIdForUpdate(teacherId).ifPresent(TeacherIntro::failGeneration);
    }
}
