package com.sudam.domain.tutoring.service;

import com.sudam.domain.tutoring.dto.response.LastAccountResponse;
import com.sudam.domain.tutoring.dto.response.LastAccountResponse.Account;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringPolicy;
import com.sudam.domain.tutoring.enums.Bank;
import com.sudam.domain.tutoring.repository.TutoringPolicyRepository;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 과외 만들기 4/5를 미리 채울 지난 과외 계좌를 찾는다. 계좌번호 평문을 다루므로 로그를 남기지 않는다.
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LastAccountService {

    private final TutoringRepository tutoringRepository;
    private final TutoringPolicyRepository policyRepository;

    /***
     * 함수 기능: 선생님의 가장 최근 과외(삭제 제외, 종료 포함)의 최신 정책 계좌를 돌려준다.
     * @param teacherId 선생님 사용자 id
     * @return 계좌. 과외가 없으면 account가 null
     */
    public LastAccountResponse find(Long teacherId) {
        // 과외 만들기가 정책을 같은 트랜잭션에서 저장하므로 최근 과외에는 항상 정책이 있다. 없으면 이전 과외로 넘어가지 않고 null로 둔다.
        return tutoringRepository.findTopByTeacherIdAndDeletedAtIsNullOrderByIdDesc(teacherId)
                .flatMap(tutoring -> policyRepository.findTopByTutoringIdOrderByEffectiveCycleNoDescIdDesc(tutoring.getId())
                        .map(policy -> toAccount(tutoring, policy)))
                .map(LastAccountResponse::new)
                .orElseGet(LastAccountResponse::empty);
    }

    // 다시 보냈을 때 같은 bank_code로 저장되고 프론트 은행 시트에서 고를 수 있도록 목록 이름으로 바꾼다.
    private Account toAccount(Tutoring tutoring, TutoringPolicy policy) {
        String bankName = BankCatalog.findByCode(policy.getBankCode())
                .map(Bank::getDisplayName)
                .orElse(policy.getBankName());
        return new Account(policy.getBankCode(), bankName, policy.getAccountNumber(), policy.getAccountHolder(),
                tutoring.getId());
    }
}
