package com.mnjlabs.zoheret.service;

import com.mnjlabs.zoheret.domain.Rating;
import com.mnjlabs.zoheret.dto.RatingDtos.RatingSummary;
import com.mnjlabs.zoheret.repository.RatingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** Stores stars and counts averages. Who may rate whom, and when, is decided in {@link BookingService}. */
@Service
public class RatingService {
    private final RatingRepository ratings;
    private final Clock clock;

    public RatingService(RatingRepository ratings, Clock clock) {
        this.ratings = ratings;
        this.clock = clock;
    }

    @Transactional
    public void save(UUID bookingId, UUID authorId, UUID subjectId, int stars) {
        Rating r = ratings.findByBookingIdAndAuthorId(bookingId, authorId).orElseGet(() -> {
            Rating created = new Rating();
            created.setId(UUID.randomUUID());
            created.setBookingId(bookingId);
            created.setAuthorId(authorId);
            created.setSubjectId(subjectId);
            return created;
        });
        r.setStars((short) stars);
        r.setUpdatedAt(clock.instant());
        ratings.saveAndFlush(r);
    }

    /** People without ratings are missing from the map. */
    @Transactional(readOnly = true)
    public Map<UUID, RatingSummary> of(Collection<UUID> people) {
        return people.isEmpty() ? Map.of() : ratings.averages(people).stream().collect(Collectors.toMap(
                RatingRepository.Average::getSubjectId,
                a -> new RatingSummary(Math.round(a.getAverage() * 10) / 10.0, a.getCount())));
    }

    @Transactional(readOnly = true)
    public RatingSummary of(UUID person) {
        return of(List.of(person)).getOrDefault(person, RatingSummary.NONE);
    }

    /** Stars this person gave, by booking. */
    @Transactional(readOnly = true)
    public Map<UUID, Integer> givenBy(UUID authorId, Collection<UUID> bookingIds) {
        return bookingIds.isEmpty() ? Map.of() : ratings.findByAuthorIdAndBookingIdIn(authorId, bookingIds).stream()
                .collect(Collectors.toMap(Rating::getBookingId, r -> (int) r.getStars()));
    }
}
