package com.sudam.global.validation;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("이름 칸 이모지 검사")
class NoEmojiValidatorTest {

    private final NoEmojiValidator validator = new NoEmojiValidator();

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "윤서아", "Seo-a Yoon", "김민준2", "박도윤(형)", "이·하나", "O'Neil", "ㅇㅇ", "山田", "José", "#1", "*"})
    @DisplayName("한글 · 영문 · 숫자 · 공백 · 문장부호 · 다른 언어 글자는 통과한다")
    void 통과(String value) {
        assertThat(validator.isValid(value, null)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"윤서아😀", "❤️서아", "서아☀", "서아⭐", "🇰🇷", "1️⃣반", "👨‍👩‍👧", "👍🏽", "서아🏽", "🫠"})
    @DisplayName("그림 이모지 · 국기 · 키캡 · 피부색 · 합친 이모지는 막는다")
    void 막음(String value) {
        assertThat(validator.isValid(value, null)).isFalse();
    }
}
