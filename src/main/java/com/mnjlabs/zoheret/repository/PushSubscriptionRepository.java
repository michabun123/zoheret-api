package com.mnjlabs.zoheret.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.mnjlabs.zoheret.domain.PushSubscription;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PushSubscriptionRepository extends JpaRepository<PushSubscription, UUID> {

    List<PushSubscription> findByUserId(UUID userId);

    Optional<PushSubscription> findByEndpoint(String endpoint);

    void deleteByUserIdAndEndpoint(UUID userId, String endpoint);
}
