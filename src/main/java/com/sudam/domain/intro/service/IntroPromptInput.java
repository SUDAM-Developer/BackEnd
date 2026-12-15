package com.sudam.domain.intro.service;

import com.sudam.domain.intro.dto.IntroInputs;
import com.sudam.domain.user.enums.Subject;

import java.util.Set;

/**
 * 생성 시작 때 트랜잭션 안에서 복사해 둔 프롬프트 재료. AI 호출은 트랜잭션 밖이라 엔티티를 넘기지 않는다.
 * 선생님 이름 · 연락처는 일부러 담지 않는다.
 */
public record IntroPromptInput(
        Set<Subject> subjects,
        String subjectOther,
        String schoolMajor,
        IntroInputs inputs,
        String achievementLine
) {

    public IntroPromptInput {
        subjects = Set.copyOf(subjects);
    }
}
