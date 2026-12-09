package com.sudam.domain.share.service.message;

import com.sudam.domain.share.dto.request.CreateShareRequest;
import com.sudam.domain.share.enums.ShareKind;

import java.util.Set;

/**
 * 공유 종류별로 다른 부분(검증 · 메시지)만 맡는다. 기록 저장 · 응답 조립은 ShareService가 한다.
 * 새 종류는 이 인터페이스의 구현체를 추가하는 것으로 끝난다.
 */
public interface ShareMessageStrategy {

    String SEPARATOR = " · ";

    // 이 구현체가 맡는 종류. 두 구현체가 같은 종류를 맡으면 ShareService 생성 때 기동이 실패한다.
    Set<ShareKind> kinds();

    /***
     * 함수 기능: 원인 데이터와 받는 사람을 검증하고 보낼 메시지를 만든다.
     * @param teacherId 로그인한 선생님 (users.id)
     * @param request   종류 · 원인 ID · 받는 사람
     * @return 받는 사람 · 원인 · 메시지
     */
    ShareDraft create(Long teacherId, CreateShareRequest request);

    // 원인 데이터가 없는 종류(초대)만 false로 바꾼다.
    default boolean requiresSourceId() {
        return true;
    }

    static String won(int amount) {
        return String.format("%,d원", amount);
    }
}
