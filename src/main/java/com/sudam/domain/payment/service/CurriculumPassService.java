package com.sudam.domain.payment.service;

import com.sudam.domain.payment.dto.response.CurriculumPassResponse;
import com.sudam.domain.payment.entity.CurriculumPass;
import com.sudam.domain.payment.exception.PaymentException;
import com.sudam.domain.payment.exception.code.PaymentErrorCode;
import com.sudam.domain.payment.repository.CurriculumPassRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CurriculumPassService {

    private final CurriculumPassRepository curriculumPassRepository;
    private final Clock clock;

    /***
     * 함수 기능: '학생 문의가 아직 없다면 · 1개월 연장 (1회)' (1.2.5). 사용 전 · 만료 전 · 연장 0회일 때만 기한을 1개월 늘린다.
     * @param teacherId 로그인한 선생님 (= users.id)
     * @param passId 이용권 ID. 내 이용권이 아니면 PAYMENT404_2
     */
    @Transactional
    public CurriculumPassResponse extend(Long teacherId, Long passId) {
        CurriculumPass pass = curriculumPassRepository.findById(passId)
                .filter(found -> found.getTeacher().getId().equals(teacherId))
                .orElseThrow(() -> new PaymentException(PaymentErrorCode.PASS_NOT_FOUND));
        LocalDateTime now = LocalDateTime.now(clock);

        pass.extend(now);
        log.info("[이용권 연장] passId={}", passId);
        return CurriculumPassResponse.of(pass, now);
    }
}
