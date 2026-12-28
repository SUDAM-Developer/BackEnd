package com.sudam.domain.intro.config;

import com.sudam.domain.intro.enums.IntroSectionKey;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Map;

/**
 * 소개서 화면 숫자 (sudam.intro). 인기 선생님 소개서 DB 통계는 DB에 두지 않고 설정값으로 둔다.
 * DB가 바뀌면 숫자만 바꾼다 (11.2.2).
 *
 * @param referenceCount 인기 선생님 소개서 건수 N의 대체값. 응답은 사례 DB 건수를 쓰고, 사례 파일을 못 읽었을 때만 이 값을 쓴다
 * @param typicalLength  인기 선생님 소개서의 보통 길이 범위 (11.2.4 '보통 900~2,300자')
 * @param usagePercent   칸별 사용 비율 (11.2.3 'N건 중 49%가 쓴 칸'). 근거 있는 통계가 없어 지금은 비워 둔다 (응답 null)
 */
@ConfigurationProperties(prefix = "sudam.intro")
public record IntroProperties(Integer referenceCount, TypicalLength typicalLength,
                              Map<IntroSectionKey, Integer> usagePercent) {

    public record TypicalLength(int min, int max) {
    }

    public Integer usagePercentOf(IntroSectionKey key) {
        return usagePercent == null ? null : usagePercent.get(key);
    }
}
