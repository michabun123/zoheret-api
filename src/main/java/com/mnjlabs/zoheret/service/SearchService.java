package com.mnjlabs.zoheret.service;

import com.mnjlabs.zoheret.domain.*;
import com.mnjlabs.zoheret.dto.CleanerDtos.*;
import com.mnjlabs.zoheret.dto.RatingDtos.RatingSummary;
import com.mnjlabs.zoheret.exception.ApiException;
import com.mnjlabs.zoheret.exception.ErrorCode;
import com.mnjlabs.zoheret.repository.BookingRepository;
import com.mnjlabs.zoheret.repository.CleanerProfileRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Finds cleaning ladies for a city, time and frequency. The database narrows by city; calendar rules
 * (hours, days off, repeating visits) run in Java, where they are shared with booking and unit tested.
 */
@Service
public class SearchService {
    private static final int MAX_RESULTS = 100;

    private final CleanerProfileRepository cleaners;
    private final BookingRepository bookings;
    private final RatingService ratings;
    private final Clock clock;

    public SearchService(CleanerProfileRepository cleaners, BookingRepository bookings, RatingService ratings, Clock clock) {
        this.cleaners = cleaners;
        this.bookings = bookings;
        this.ratings = ratings;
        this.clock = clock;
    }

    /**
     * Without date and time the search shows everyone in the city; the language filter matches any of the given ones.
     * minRating is compared with the average as it is shown; 0 means any, also without ratings.
     */
    public record Criteria(String cityCode, LocalDate date, LocalTime time, int durationMinutes, Frequency frequency,
                           Set<Language> languages, double minRating) {
    }

    @Transactional(readOnly = true)
    public List<SearchResultResponse> search(Criteria c) {
        List<CleanerProfile> found = cleaners.findVisibleInCity(c.cityCode()).stream()
                .filter(p -> c.languages().isEmpty() || !Collections.disjoint(p.getLanguages(), c.languages()))
                .toList();
        if (c.date() != null) {
            if (c.date().isBefore(LocalDate.now(clock))) {
                throw new ApiException(ErrorCode.DATE_IN_PAST, "The date has passed");
            }
            found = c.time() != null ? freeAt(found, new VisitSeries(c.date(), c.time(), c.durationMinutes(), c.frequency()))
                    : found.stream().filter(p -> worksOn(p, c.date())).toList();
        }
        Map<UUID, RatingSummary> stars = ratings.of(found.stream().map(CleanerProfile::getUserId).toList());
        return found.stream().map(p -> toResult(p, c, stars.getOrDefault(p.getUserId(), RatingSummary.NONE)))
                .filter(r -> r.cleaner().rating().average() >= c.minRating())
                .sorted(Comparator.comparingInt(SearchResultResponse::visitTotal)
                .thenComparingInt(SearchResultResponse::pricePerHour).thenComparing(r -> r.cleaner().name())).limit(MAX_RESULTS).toList();
    }

    @Transactional(readOnly = true)
    public PublicCleanerResponse get(UUID cleanerId) {
        return cleaners.findById(cleanerId).filter(CleanerProfile::isVisible).map(p -> CleanerService.toPublic(p, ratings.of(cleanerId)))
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Profile not found"));
    }

    private List<CleanerProfile> freeAt(List<CleanerProfile> candidates, VisitSeries visit) {
        List<CleanerProfile> working = candidates.stream().filter(p -> p.worksAt(visit)).toList();
        if (working.isEmpty()) {
            return working;
        }
        Set<UUID> busy = bookings.findForCleaners(working.stream().map(CleanerProfile::getUserId).toList(),
                        List.of(BookingStatus.ACCEPTED)).stream()
                .filter(b -> b.series().conflictsWith(visit))
                .map(b -> b.getCleaner().getId()).collect(Collectors.toSet());
        return working.stream().filter(p -> !busy.contains(p.getUserId())).toList();
    }

    private static boolean worksOn(CleanerProfile p, LocalDate date) {
        return !p.getDaysOff().contains(date)
                && p.getWorkDays().stream().anyMatch(d -> d.dayOfWeek() == date.getDayOfWeek());
    }

    private static SearchResultResponse toResult(CleanerProfile p, Criteria c, RatingSummary rating) {
        CityPrice price = p.priceIn(c.cityCode()).orElseThrow();
        return new SearchResultResponse(CleanerService.toPublic(p, rating), price.pricePerHour(), price.transportPrice(),
                visitTotal(price.pricePerHour(), price.transportPrice(), c.durationMinutes()));
    }

    static int visitTotal(int pricePerHour, int transportPrice, int durationMinutes) {
        return (int) Math.round(pricePerHour * durationMinutes / 60.0) + transportPrice;
    }
}
