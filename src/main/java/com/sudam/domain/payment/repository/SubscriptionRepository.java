package com.sudam.domain.payment.repository;

import com.sudam.domain.payment.entity.Subscription;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface SubscriptionRepository extends JpaRepository<Subscription, Long> {

    Optional<Subscription> findByTeacherId(Long teacherId);
}
