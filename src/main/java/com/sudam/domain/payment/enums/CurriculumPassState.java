package com.sudam.domain.payment.enums;

/**
 * 커리큘럼 이용권 상태 (계산값, 11.5.3). 사용함 = used_at 있음, 만료 = 미사용이고 expires_at ≤ 지금.
 */
public enum CurriculumPassState {
    AVAILABLE,
    USED,
    EXPIRED,
}
