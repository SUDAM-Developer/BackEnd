package com.sudam.global.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.util.unit.DataSize;

import java.io.IOException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("application.yaml 업로드 설정")
class MultipartPropertiesTest {

    private static final String PREFIX = "spring.servlet.multipart.";

    @Test
    @DisplayName("허용하는 가장 큰 파일도 디스크 임시 파일 없이 메모리에서 처리한다")
    void 임시_파일_없음() throws IOException {
        // given
        List<PropertySource<?>> sources =
                new YamlPropertySourceLoader().load("application", new ClassPathResource("application.yaml"));

        // when
        DataSize maxFileSize = size(sources, "max-file-size");
        DataSize threshold = size(sources, "file-size-threshold");
        DataSize maxRequestSize = size(sources, "max-request-size");

        // then  상담 캡처에는 실명 · 연락처가 있을 수 있어 디스크에 쓰지 않는다
        assertThat(threshold).isGreaterThanOrEqualTo(maxFileSize);
        assertThat(maxRequestSize).isGreaterThan(maxFileSize);
    }

    private static DataSize size(List<PropertySource<?>> sources, String name) {
        Object value = sources.getFirst().getProperty(PREFIX + name);
        assertThat(value).as(PREFIX + name).isNotNull();
        return DataSize.parse(value.toString());
    }
}
