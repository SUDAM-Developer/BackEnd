package com.sudam.domain.user.repository;

import com.sudam.domain.user.entity.User;
import com.sudam.domain.user.enums.Provider;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByProviderAndProviderId(Provider provider, String providerId);

    // 같은 사용자의 요청을 한 줄로 세운다 (SELECT … FOR UPDATE). 푸시 토큰 저장이 연달아 와도 행이 하나만 생긴다.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") Long id);
}
