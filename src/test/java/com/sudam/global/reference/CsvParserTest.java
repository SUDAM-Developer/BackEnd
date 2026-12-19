package com.sudam.global.reference;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("CsvParser 사례 DB CSV 파서")
class CsvParserTest {

    @Test
    @DisplayName("따옴표 안의 쉼표 · 겹따옴표 · 줄바꿈은 한 칸으로 읽는다")
    void 따옴표_칸() {
        // given
        String csv = "a,\"b, c\",\"say \"\"hi\"\"\"\n\"line1\nline2\",x,\n";

        // when
        List<List<String>> records = CsvParser.parse(csv);

        // then
        assertThat(records).containsExactly(
                List.of("a", "b, c", "say \"hi\""),
                List.of("line1\nline2", "x", ""));
    }

    @Test
    @DisplayName("BOM · CRLF · 빈 줄을 견디고, 마지막 줄에 줄바꿈이 없어도 읽는다")
    void BOM_CRLF() {
        // given
        String csv = "﻿헤더1,헤더2\r\n\r\n값1,\"1,000\"";

        // when
        List<List<String>> records = CsvParser.parse(csv);

        // then
        assertThat(records).containsExactly(List.of("헤더1", "헤더2"), List.of("값1", "1,000"));
    }

    @Test
    @DisplayName("칸 수가 모자란 줄은 건너뛰고 나머지 줄만 돌려준다 (기동을 막지 않음)")
    void 깨진_줄_건너뜀() {
        // given
        String csv = "a,b,c\n1,2,3\n깨진 줄\n4,5,6,,,\n";

        // when
        List<List<String>> rows = ReferenceCsv.rows(csv, 3, "test");

        // then
        assertThat(rows).containsExactly(List.of("1", "2", "3"), List.of("4", "5", "6"));
    }

    @Test
    @DisplayName("닫히지 않은 따옴표는 파일 끝까지 한 칸이 되어 그 줄은 칸 수 검사에서 걸러진다")
    void 닫히지_않은_따옴표() {
        // given
        String csv = "a,b\n1,2\n\"열린,3\n";

        // when
        List<List<String>> rows = ReferenceCsv.rows(csv, 2, "test");

        // then
        assertThat(rows).containsExactly(List.of("1", "2"));
    }

    @Test
    @DisplayName("classpath에 없는 파일은 예외 없이 빈 목록이다")
    void 파일_없음() {
        // when & then
        assertThat(ReferenceCsv.load("reference/none.csv", 3)).isEmpty();
    }
}
