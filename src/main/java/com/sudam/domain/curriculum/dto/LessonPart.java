package com.sudam.domain.curriculum.dto;

/**
 * 한 번 수업 구성의 한 칸 (curricula.lesson_structure JSON). 예: 숙제 확인 10분.
 */
public record LessonPart(String part, int minutes) {
}
