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
import java.util.*;
import java.util.stream.Collectors;

/** The cleaning lady's own profile and calendar. */
@Service
public class CleanerService {
    private static final int MAX_CALENDAR_DAYS = 100;

    private final CleanerProfileRepository cleaners;
    private final BookingRepository bookings;
    private final CityService cities;
    private final Clock clock;

    public CleanerService(CleanerProfileRepository cleaners, BookingRepository bookings, CityService cities, Clock clock) {
        this.cleaners = cleaners;
        this.bookings = bookings;
        this.cities = cities;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public CleanerProfileResponse get(UUID userId) {
        return toResponse(find(userId));
    }

    @Transactional
    public CleanerProfileResponse update(UUID userId, CleanerProfileRequest request) {
        requireUnique(request.cities().stream().map(CityPriceDto::cityCode).toList());
        requireUnique(request.workDays().stream().map(WorkDayDto::dayOfWeek).toList());
        cities.requireKnown(request.cities().stream().map(CityPriceDto::cityCode).toList());
        CleanerProfile p = find(userId);
        p.getUser().requireName();
        p.setAbout(request.about().strip());
        p.setContactMethod(request.contactMethod());
        p.setContactFrom(request.contactFrom());
        p.setContactTo(request.contactTo());
        p.setVisible(request.visible());
        replace(p.getLanguages(), request.languages());
        replace(p.getCities(), request.cities().stream()
                .map(c -> new CityPrice(c.cityCode(), c.pricePerHour(), c.transportPrice())).toList());
        replace(p.getWorkDays(), request.workDays().stream()
                .map(d -> new WorkDay(d.dayOfWeek(), d.startTime(), d.endTime())).toList());
        return toResponse(p);
    }

    @Transactional(readOnly = true)
    public CalendarResponse calendar(UUID userId, LocalDate from, LocalDate to) {
        if (to.isBefore(from) || from.plusDays(MAX_CALENDAR_DAYS).isBefore(to)) {
            throw new ApiException(ErrorCode.VALIDATION, "The date range is not valid");
        }
        CleanerProfile p = find(userId);
        List<CalendarEntry> visits = bookings
                .findForCleaners(List.of(userId), List.of(BookingStatus.ACCEPTED, BookingStatus.PENDING)).stream()
                .flatMap(b -> b.series().datesBetween(from, to).stream().map(date -> new CalendarEntry(date,
                        b.getStartTime(), b.getDurationMinutes(), b.getId(), b.getCityCode(),
                        b.getStatus() == BookingStatus.ACCEPTED)))
                .sorted(Comparator.comparing(CalendarEntry::date).thenComparing(CalendarEntry::startTime)).toList();
        List<LocalDate> daysOff = p.getDaysOff().stream().filter(d -> !d.isBefore(from) && !d.isAfter(to)).sorted().toList();
        return new CalendarResponse(visits, daysOff, workDays(p));
    }

    @Transactional
    public void addDayOff(UUID userId, LocalDate day) {
        LocalDate today = LocalDate.now(clock);
        if (day.isBefore(today) || day.isAfter(today.plusYears(1))) {
            throw new ApiException(ErrorCode.DATE_IN_PAST, "Choose a day within the coming year");
        }
        Set<LocalDate> daysOff = find(userId).getDaysOff();
        daysOff.removeIf(d -> d.isBefore(today));
        daysOff.add(day);
    }

    @Transactional
    public void removeDayOff(UUID userId, LocalDate day) {
        find(userId).getDaysOff().remove(day);
    }

    static PublicCleanerResponse toPublic(CleanerProfile p, RatingSummary rating) {
        return new PublicCleanerResponse(p.getUserId(), p.getUser().getName(), p.getAbout(),
                new TreeSet<>(p.getLanguages()), cityPrices(p), workDays(p), rating);
    }

    private static CleanerProfileResponse toResponse(CleanerProfile p) {
        boolean complete = !p.getCities().isEmpty() && !p.getLanguages().isEmpty() && !p.getWorkDays().isEmpty();
        return new CleanerProfileResponse(p.getAbout(), new TreeSet<>(p.getLanguages()), cityPrices(p), workDays(p),
                p.getContactMethod(), p.getContactFrom(), p.getContactTo(), p.isVisible(), complete);
    }

    private static List<CityPriceDto> cityPrices(CleanerProfile p) {
        return p.getCities().stream().map(CityPriceDto::of).sorted(Comparator.comparing(CityPriceDto::cityCode)).toList();
    }

    private static List<WorkDayDto> workDays(CleanerProfile p) {
        return p.getWorkDays().stream().map(WorkDayDto::of).sorted(Comparator.comparing(WorkDayDto::dayOfWeek)).toList();
    }

    private CleanerProfile find(UUID userId) {
        return cleaners.findById(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Profile not found"));
    }

    private static void requireUnique(List<?> values) {
        if (values.stream().collect(Collectors.toSet()).size() != values.size()) {
            throw new ApiException(ErrorCode.VALIDATION, "Each city and each day may appear only once");
        }
    }

    private static <T> void replace(Set<T> current, Collection<T> wanted) {
        current.retainAll(Set.copyOf(wanted));
        current.addAll(wanted);
    }
}
