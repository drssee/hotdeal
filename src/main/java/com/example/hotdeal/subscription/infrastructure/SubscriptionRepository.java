package com.example.hotdeal.subscription.infrastructure;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.hotdeal.subscription.domain.Subscription;

/** 구독 조회. */
public interface SubscriptionRepository extends JpaRepository<Subscription, Long> {

    /** id 순: 한 사용자의 구독 여러 개가 맞으면 먼저 만든 구독으로 기록하기 위해. */
    List<Subscription> findByEnabledTrueOrderByIdAsc();
}
