package com.sudam.domain.user.event;

import com.sudam.domain.user.enums.Provider;

/**
 * 회원 탈퇴 트랜잭션에서 발행한다. 탈퇴가 provider_id를 비우므로 비우기 전 값을 담아 둔다.
 * 외부 호출(카카오 연결 끊기)은 커밋 뒤 {@link UserWithdrawnListener}가 맡는다.
 *
 * @param userId     탈퇴한 회원
 * @param provider   소셜 공급자
 * @param providerId 공급자 회원 식별자 (카카오 회원번호)
 */
public record UserWithdrawnEvent(Long userId, Provider provider, String providerId) {
}
