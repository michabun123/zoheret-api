package com.mnjlabs.zoheret.repository;

import com.mnjlabs.zoheret.domain.Rating;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RatingRepository extends JpaRepository<Rating, UUID> {

    interface Average {
        UUID getSubjectId();

        double getAverage();

        long getCount();
    }

    @Query("""
            select r.subjectId as subjectId, avg(r.stars) as average, count(r) as count
            from Rating r where r.subjectId in :people group by r.subjectId""")
    List<Average> averages(Collection<UUID> people);

    Optional<Rating> findByBookingIdAndAuthorId(UUID bookingId, UUID authorId);

    List<Rating> findByAuthorIdAndBookingIdIn(UUID authorId, Collection<UUID> bookingIds);
}
