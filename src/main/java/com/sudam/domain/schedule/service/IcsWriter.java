package com.sudam.domain.schedule.service;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * ICS(RFC 5545) 글자를 만든다. 시각은 한국 시간(Asia/Seoul) 기준으로 적고, 줄은 75바이트에서 접는다.
 */
final class IcsWriter {

    private static final DateTimeFormatter LOCAL = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss");
    private static final DateTimeFormatter DATE = DateTimeFormatter.BASIC_ISO_DATE;
    private static final int MAX_LINE_BYTES = 75;

    private final List<String> lines = new ArrayList<>();
    private final String stamp;

    IcsWriter(String calendarName, LocalDateTime nowUtc) {
        this.stamp = nowUtc.format(LOCAL) + "Z";
        lines.add("BEGIN:VCALENDAR");
        lines.add("VERSION:2.0");
        lines.add("PRODID:-//SUDAM//Calendar//KO");
        lines.add("CALSCALE:GREGORIAN");
        lines.add("METHOD:PUBLISH");
        lines.add("X-WR-CALNAME:" + escape(calendarName));
        lines.add("X-WR-TIMEZONE:Asia/Seoul");
        // 캘린더 앱에 1시간마다 다시 가져가 달라고 알린다 (앱마다 따르지 않을 수 있다).
        lines.add("REFRESH-INTERVAL;VALUE=DURATION:PT1H");
        lines.add("X-PUBLISHED-TTL:PT1H");
        lines.add("BEGIN:VTIMEZONE");
        lines.add("TZID:Asia/Seoul");
        lines.add("BEGIN:STANDARD");
        lines.add("DTSTART:19700101T000000");
        lines.add("TZOFFSETFROM:+0900");
        lines.add("TZOFFSETTO:+0900");
        lines.add("TZNAME:KST");
        lines.add("END:STANDARD");
        lines.add("END:VTIMEZONE");
    }

    static LocalDateTime utc(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    void timed(String uid, LocalDateTime start, LocalDateTime end, String summary) {
        lines.add("BEGIN:VEVENT");
        lines.add("UID:" + uid);
        lines.add("DTSTAMP:" + stamp);
        lines.add("DTSTART;TZID=Asia/Seoul:" + start.format(LOCAL));
        lines.add("DTEND;TZID=Asia/Seoul:" + end.format(LOCAL));
        lines.add("SUMMARY:" + escape(summary));
        lines.add("END:VEVENT");
    }

    void allDay(String uid, LocalDate date, String summary) {
        lines.add("BEGIN:VEVENT");
        lines.add("UID:" + uid);
        lines.add("DTSTAMP:" + stamp);
        lines.add("DTSTART;VALUE=DATE:" + date.format(DATE));
        lines.add("DTEND;VALUE=DATE:" + date.plusDays(1).format(DATE));
        lines.add("SUMMARY:" + escape(summary));
        lines.add("TRANSP:TRANSPARENT");
        lines.add("END:VEVENT");
    }

    String build() {
        List<String> all = new ArrayList<>(lines);
        all.add("END:VCALENDAR");
        StringBuilder out = new StringBuilder();
        for (String line : all) {
            out.append(fold(line)).append("\r\n");
        }
        return out.toString();
    }

    static String escape(String value) {
        return value.replace("\\", "\\\\")
                .replace(";", "\\;")
                .replace(",", "\\,")
                .replaceAll("\\r\\n|\\r|\\n", "\\\\n");
    }

    // 한 줄이 75바이트(UTF-8)를 넘으면 접고 다음 줄을 공백으로 시작한다. 한글 글자 중간에서 자르지 않는다.
    static String fold(String line) {
        StringBuilder out = new StringBuilder();
        int bytes = 0;
        int limit = MAX_LINE_BYTES;
        for (int i = 0; i < line.length(); ) {
            int codePoint = line.codePointAt(i);
            String ch = new String(Character.toChars(codePoint));
            int size = ch.getBytes(StandardCharsets.UTF_8).length;
            if (bytes + size > limit) {
                out.append("\r\n ");
                bytes = 0;
                limit = MAX_LINE_BYTES - 1;
            }
            out.append(ch);
            bytes += size;
            i += Character.charCount(codePoint);
        }
        return out.toString();
    }
}
