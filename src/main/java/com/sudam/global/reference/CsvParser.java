package com.sudam.global.reference;

import java.util.ArrayList;
import java.util.List;

/**
 * 사례 DB CSV를 읽는 작은 RFC 4180 파서. 의존성을 늘리지 않으려고 직접 둔다.
 * 따옴표로 감싼 칸 안의 쉼표 · 줄바꿈 · 겹따옴표("")를 처리하고, 첫 줄의 BOM과 CRLF를 견딘다.
 * 칸 수 검사는 호출하는 쪽이 한다 (깨진 줄을 건너뛰고 경고만 남기려고).
 */
public final class CsvParser {

    private static final char QUOTE = '"';
    private static final char COMMA = ',';
    private static final char BOM = '﻿';

    private CsvParser() {
    }

    /***
     * 함수 기능: CSV 글 전체를 줄(칸 목록) 목록으로 바꾼다. 빈 줄은 건너뛴다.
     *          닫히지 않은 따옴표는 파일 끝까지를 한 칸으로 본다 (칸 수가 맞지 않아 호출 쪽에서 걸러진다).
     * @param text CSV 원문
     * @return 줄마다 칸 목록 (헤더 포함)
     */
    public static List<List<String>> parse(String text) {
        List<List<String>> records = new ArrayList<>();
        List<String> fields = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean inQuotes = false;
        boolean fieldStarted = false;
        int start = !text.isEmpty() && text.charAt(0) == BOM ? 1 : 0;

        for (int i = start; i < text.length(); i++) {
            char c = text.charAt(i);
            if (inQuotes) {
                if (c == QUOTE) {
                    if (i + 1 < text.length() && text.charAt(i + 1) == QUOTE) {
                        field.append(QUOTE);
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    field.append(c);
                }
                continue;
            }
            if (c == QUOTE && field.isEmpty()) {
                inQuotes = true;
                fieldStarted = true;
            } else if (c == COMMA) {
                fields.add(field.toString());
                field.setLength(0);
                fieldStarted = true;
            } else if (c == '\r' || c == '\n') {
                if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') {
                    i++;
                }
                endRecord(records, fields, field, fieldStarted);
                fields = new ArrayList<>();
                fieldStarted = false;
            } else {
                field.append(c);
                fieldStarted = true;
            }
        }
        endRecord(records, fields, field, fieldStarted || inQuotes);
        return records;
    }

    private static void endRecord(List<List<String>> records, List<String> fields, StringBuilder field,
                                  boolean fieldStarted) {
        if (!fieldStarted && fields.isEmpty()) {
            return;
        }
        fields.add(field.toString());
        field.setLength(0);
        records.add(List.copyOf(fields));
    }
}
