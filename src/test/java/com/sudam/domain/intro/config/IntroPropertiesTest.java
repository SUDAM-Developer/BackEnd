package com.sudam.domain.intro.config;

import com.sudam.domain.intro.enums.IntroSectionKey;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("소개서 화면 숫자 설정 (application.yaml)")
class IntroPropertiesTest {

    @Test
    @DisplayName("근거가 없는 칸별 사용 비율은 두지 않고, 사례 DB에서 나온 건수와 보통 길이는 있다")
    void 설정값() throws IOException {
        // given
        MutablePropertySources sources = new MutablePropertySources();
        new YamlPropertySourceLoader().load("application", new ClassPathResource("application.yaml"))
                .forEach(sources::addLast);

        // when
        IntroProperties properties = new Binder(ConfigurationPropertySources.from(sources))
                .bind("sudam.intro", IntroProperties.class).get();

        // then
        assertThat(IntroSectionKey.values()).allSatisfy(key -> assertThat(properties.usagePercentOf(key)).isNull());
        assertThat(properties.referenceCount()).isEqualTo(500);
        assertThat(properties.typicalLength()).isEqualTo(new IntroProperties.TypicalLength(900, 2300));
    }
}
