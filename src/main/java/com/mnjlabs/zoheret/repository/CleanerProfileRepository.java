package com.mnjlabs.zoheret.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.mnjlabs.zoheret.domain.CleanerProfile;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CleanerProfileRepository extends JpaRepository<CleanerProfile, UUID> {

    @Query("""
            select p from CleanerProfile p join fetch p.user join p.cities c
            where p.visible = true and c.cityCode = :cityCode""")
    List<CleanerProfile> findVisibleInCity(String cityCode);

    /** Serializes decisions about one cleaning lady's calendar, so two visits cannot be accepted for the same time. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from CleanerProfile p where p.userId = :userId")
    Optional<CleanerProfile> findForUpdate(UUID userId);
}
