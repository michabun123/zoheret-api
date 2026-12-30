package com.mnjlabs.zoheret.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.mnjlabs.zoheret.domain.Booking;
import com.mnjlabs.zoheret.domain.BookingStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BookingRepository extends JpaRepository<Booking, UUID> {

    @Query("""
            select b from Booking b join fetch b.client join fetch b.cleaner
            where b.client.id = :userId or b.cleaner.id = :userId
            order by b.createdAt desc""")
    List<Booking> findForUser(UUID userId, Pageable page);

    @Query("""
            select b from Booking b join fetch b.client join fetch b.cleaner
            where b.cleaner.id in :cleanerIds and b.status in :statuses""")
    List<Booking> findForCleaners(Collection<UUID> cleanerIds, Collection<BookingStatus> statuses);

    Optional<Booking> findByClientIdAndCleanerIdAndStartDateAndStartTimeAndStatus(
            UUID clientId, UUID cleanerId, LocalDate startDate, LocalTime startTime, BookingStatus status);

    long countByClientIdAndStatus(UUID clientId, BookingStatus status);

    @Modifying
    @Query("""
            update Booking b set b.status = com.mnjlabs.zoheret.domain.BookingStatus.EXPIRED,
                b.updatedAt = :now, b.version = b.version + 1
            where b.status = com.mnjlabs.zoheret.domain.BookingStatus.PENDING and b.startDate < :today""")
    int expirePendingBefore(LocalDate today, Instant now);
}
