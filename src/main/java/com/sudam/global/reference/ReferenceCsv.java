package com.sudam.global.reference;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 사례 DB CSV(classpath)를 읽어 데이터 줄만 돌려준다. 사례는 프롬프트를 거드는 보조 자료라,
 * 파일이 없거나 줄이 깨져도 기동을 막지 않고 경고만 남긴다 (사례 없이도 생성은 된다).
 */
@Slf4j
public final class ReferenceCsv {

    private ReferenceCsv() {
    }

    /***
     * 함수 기능: classpath의 CSV를 읽어 헤더를 뺀 데이터 줄을 돌려준다.
     * @param path        classpath 경로 (예: reference/intro-references.csv)
     * @param columnCount 한 줄에 있어야 하는 칸 수. 모자라면 그 줄을 건너뛴다 (뒤에 남는 빈 칸은 괜찮다)
     * @return 데이터 줄 (못 읽으면 빈 목록)
     */
    public static List<List<String>> load(String path, int columnCount) {
        ClassPathResource resource = new ClassPathResource(path);
        try (InputStream in = resource.getInputStream()) {
            return rows(new String(in.readAllBytes(), StandardCharsets.UTF_8), columnCount, path);
        } catch (IOException e) {
            log.warn("[사례 DB] {} 를 읽지 못해 사례 없이 진행: {}", path, e.getMessage());
            return List.of();
        }
    }

    /***
     * 함수 기능: CSV 글에서 헤더를 빼고, 칸 수가 모자란 줄은 경고를 남기고 건너뛴다.
     * @param source 로그에 남길 출처 이름
     */
    public static List<List<String>> rows(String text, int columnCount, String source) {
        List<List<String>> records = CsvParser.parse(text);
        List<List<String>> rows = new ArrayList<>();
        for (int i = 1; i < records.size(); i++) {
            List<String> record = records.get(i);
            if (record.size() < columnCount) {
                log.warn("[사례 DB] {} {}번째 줄 칸 수가 모자라 건너뜀: 기대 {}, 받음 {}", source, i + 1, columnCount,
                        record.size());
                continue;
            }
            rows.add(record.subList(0, columnCount).stream().map(String::strip).toList());
        }
        return rows;
    }

    /** '명시 없음' · '—' · 빈 칸처럼 내용이 없는 칸인지. */
    public static boolean isEmptyValue(String value) {
        if (value == null) {
            return true;
        }
        String v = value.strip();
        return v.isEmpty() || v.equals("—") || v.equals("-") || v.equals("명시 없음") || v.equals("설명 없음")
                || v.equals("없음");
    }
}
