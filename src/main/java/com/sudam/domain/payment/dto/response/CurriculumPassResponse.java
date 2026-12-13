package com.sudam.domain.payment.dto.response;

import com.sudam.domain.payment.entity.CurriculumPass;
import com.sudam.domain.payment.enums.CurriculumPassState;

import java.time.LocalDateTime;

/**
 * 커리큘럼 이용권 한 개 (설정 '결제 · 이용권' 1.2.5, 연장 응답).
 *
 * @param status          AVAILABLE 사용 가능 / USED 사용함 / EXPIRED 만료
 * @param extended        연장했는지 ('· 연장함')
 * @param extendable      [1개월 연장 (1회)] 버튼을 보여 줄지
 * @param usedStudentName '사용함 · 학생 이름'. 사용 전이면 null
 */
public record CurriculumPassResponse(
        Long passId,
        CurriculumPassState status,
        LocalDateTime expiresAt,
        boolean extended,
        boolean extendable,
        String usedStudentName
) {

    public static CurriculumPassResponse of(CurriculumPass pass, LocalDateTime now) {
        return new CurriculumPassResponse(
                pass.getId(),
                pass.stateAt(now),
                pass.getExpiresAt(),
                pass.isExtended(),
                pass.isExtendableAt(now),
                pass.getUsedStudentName());
    }
}
