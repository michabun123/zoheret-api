package com.mnjlabs.zoheret.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.mnjlabs.zoheret.domain.AppUser;

import java.util.Optional;
import java.util.UUID;

public interface AppUserRepository extends JpaRepository<AppUser, UUID> {

    Optional<AppUser> findByPhone(String phone);

    boolean existsByPhone(String phone);

    @org.springframework.data.jpa.repository.Query("select u.tokensValidFrom from AppUser u where u.id = :id")
    Optional<java.time.Instant> findTokensValidFrom(UUID id);
}
