package com.sudam.domain.schedule.dto.response;

import java.time.LocalDateTime;

/**
 * 내 캘린더에 추가 (T-36, 5.1.2). 구글은 googleUrl을, 애플은 webcalUrl을 연다.
 *
 * @param feedUrl   ICS 피드 주소 (https). 설정 화면에 보여 줄 때도 이 값
 * @param webcalUrl 애플 캘린더 구독 주소 (webcal://)
 * @param googleUrl 구글 캘린더 'URL로 추가' 화면 주소
 * @param issuedAt  이 주소를 발급한 시각
 */
public record CalendarSubscriptionResponse(String feedUrl, String webcalUrl, String googleUrl,
                                           LocalDateTime issuedAt) {
}
