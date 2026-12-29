package com.mnjlabs.zoheret.service;

import com.mnjlabs.zoheret.domain.*;
import com.mnjlabs.zoheret.dto.BookingDtos.*;
import com.mnjlabs.zoheret.exception.ApiException;
import com.mnjlabs.zoheret.exception.ErrorCode;
import com.mnjlabs.zoheret.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** Life of a request: sent by a client, answered by the cleaning lady, cancelled by either side. */
@Service
public class BookingService {
    private static final Logger log = LoggerFactory.getLogger(BookingService.class);
    private static final int MAX_PENDING_PER_CLIENT = 10;
    private static final int MAX_LISTED = 200;

    private final BookingRepository bookings;
    private final CleanerProfileRepository cleaners;
    private final AppUserRepository users;
    private final CityRepository cities;
    private final NotificationService notifications;
    private final Clock clock;

    public BookingService(BookingRepository bookings, CleanerProfileRepository cleaners, AppUserRepository users,
                          CityRepository cities, NotificationService notifications, Clock clock) {
        this.bookings = bookings;
        this.cleaners = cleaners;
        this.users = users;
        this.cities = cities;
        this.notifications = notifications;
        this.clock = clock;
    }

    @Transactional
    public BookingResponse request(UUID clientId, BookingRequest r) {
        AppUser client = users.findById(clientId)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "This account no longer exists"));
        client.requireName();
        VisitSeries visit = r.series();
        if (startsInPast(visit)) {
            throw new ApiException(ErrorCode.DATE_IN_PAST, "The date has passed");
        }
        CleanerProfile cleaner = cleaners.findById(r.cleanerId()).filter(CleanerProfile::isVisible)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Profile not found"));
        CityPrice price = cleaner.priceIn(r.cityCode())
                .orElseThrow(() -> new ApiException(ErrorCode.CLEANER_UNAVAILABLE, "She does not work in this city"));
        if (!cleaner.worksAt(visit) || isBusy(cleaner.getUserId(), visit)) {
            throw new ApiException(ErrorCode.CLEANER_UNAVAILABLE, "She is not free at this time");
        }
        if (bookings.countByClientIdAndStatus(clientId, BookingStatus.PENDING) >= MAX_PENDING_PER_CLIENT) {
            throw new ApiException(ErrorCode.TOO_MANY_PENDING, "Too many requests are waiting for an answer");
        }
        Booking b = new Booking();
        b.setId(UUID.randomUUID());
        b.setClient(client);
        b.setCleaner(cleaner.getUser());
        b.setCityCode(r.cityCode());
        b.setAddress(r.address().strip());
        b.setLatitude(r.latitude());
        b.setLongitude(r.longitude());
        b.setStartDate(r.startDate());
        b.setStartTime(r.startTime());
        b.setDurationMinutes(r.durationMinutes());
        b.setFrequency(r.frequency());
        b.setNote(r.note() == null ? "" : r.note().strip());
        b.setPricePerHour(price.pricePerHour());
        b.setTransportPrice(price.transportPrice());
        b.setStatus(BookingStatus.PENDING);
        b.setCreatedAt(clock.instant());
        b.setUpdatedAt(clock.instant());
        // Flushed at once so that the unique index reports a repeated request here, not after the notification
        b = bookings.saveAndFlush(b);
        notifications.notify(b.getCleaner().getId(), NotificationType.NEW_REQUEST, b.getId());
        log.info("Booking {} requested", b.getId());
        return toResponse(b, clientId);
    }

    @Transactional
    public BookingResponse accept(UUID cleanerId, UUID bookingId) {
        cleaners.findForUpdate(cleanerId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Profile not found"));
        Booking b = findPendingFor(cleanerId, bookingId);
        if (startsInPast(b.series())) {
            throw new ApiException(ErrorCode.DATE_IN_PAST, "The date has passed");
        }
        if (isBusy(cleanerId, b.series())) {
            throw new ApiException(ErrorCode.TIME_CONFLICT, "You already agreed to another visit at this time");
        }
        return change(b, BookingStatus.ACCEPTED, NotificationType.REQUEST_ACCEPTED, cleanerId);
    }

    @Transactional
    public BookingResponse decline(UUID cleanerId, UUID bookingId) {
        return change(findPendingFor(cleanerId, bookingId), BookingStatus.DECLINED, NotificationType.REQUEST_DECLINED,
                cleanerId);
    }

    /** Ends a waiting request or an agreed visit, including all its repetitions. */
    @Transactional
    public BookingResponse cancel(UUID userId, UUID bookingId) {
        Booking b = find(userId, bookingId);
        boolean clientsOwnRequest = b.getStatus() == BookingStatus.PENDING && b.getClient().getId().equals(userId);
        if (!clientsOwnRequest && b.getStatus() != BookingStatus.ACCEPTED) {
            throw new ApiException(ErrorCode.STATUS_CHANGED, "This request can no longer be cancelled");
        }
        return change(b, BookingStatus.CANCELLED, NotificationType.BOOKING_CANCELLED, userId);
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> list(UUID userId) {
        return bookings.findForUser(userId, PageRequest.of(0, MAX_LISTED)).stream().map(b -> toResponse(b, userId)).toList();
    }

    @Transactional(readOnly = true)
    public BookingResponse get(UUID userId, UUID bookingId) {
        return toResponse(find(userId, bookingId), userId);
    }

    @Scheduled(cron = "0 5 0 * * *", zone = "${app.zone}")
    @Transactional
    public void expireOldRequests() {
        int expired = bookings.expirePendingBefore(LocalDate.now(clock), clock.instant());
        log.info("Expired {} unanswered requests", expired);
    }

    private BookingResponse change(Booking b, BookingStatus status, NotificationType type, UUID actorId) {
        b.setStatus(status);
        b.setUpdatedAt(clock.instant());
        UUID other = b.getClient().getId().equals(actorId) ? b.getCleaner().getId() : b.getClient().getId();
        notifications.notify(other, type, b.getId());
        log.info("Booking {} is now {}", b.getId(), status);
        return toResponse(b, actorId);
    }

    private Booking findPendingFor(UUID cleanerId, UUID bookingId) {
        Booking b = find(cleanerId, bookingId);
        if (b.getStatus() != BookingStatus.PENDING) {
            throw new ApiException(ErrorCode.STATUS_CHANGED, "This request was already answered or cancelled");
        }
        return b;
    }

    /** Someone else's booking looks exactly like a missing one. */
    private Booking find(UUID userId, UUID bookingId) {
        return bookings.findById(bookingId).filter(b -> b.involves(userId))
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Request not found"));
    }

    private boolean isBusy(UUID cleanerId, VisitSeries visit) {
        return bookings.findForCleaners(List.of(cleanerId), List.of(BookingStatus.ACCEPTED)).stream()
                .anyMatch(b -> b.series().conflictsWith(visit));
    }

    private boolean startsInPast(VisitSeries visit) {
        return visit.startDate().atTime(visit.startTime()).isBefore(LocalDateTime.now(clock));
    }

    /** The privacy rule of the whole application: phones, client name and address open only after "yes". */
    private BookingResponse toResponse(Booking b, UUID viewerId) {
        boolean viewerIsClient = b.getClient().getId().equals(viewerId);
        boolean agreed = b.getStatus() == BookingStatus.ACCEPTED;
        ContactResponse contact = !agreed ? null : viewerIsClient ? cleanerContact(b.getCleaner()) : clientContact(b.getClient());
        LocationResponse location = agreed || viewerIsClient ? location(b) : null;
        return new BookingResponse(b.getId(), b.getStatus(), b.getCleaner().getName(), b.getCleaner().getId(),
                b.getCityCode(), b.getStartDate(), b.getStartTime(), b.getDurationMinutes(), b.getFrequency(), b.getNote(),
                b.getPricePerHour(), b.getTransportPrice(),
                SearchService.visitTotal(b.getPricePerHour(), b.getTransportPrice(), b.getDurationMinutes()),
                contact, location, b.getCreatedAt());
    }

    private ContactResponse cleanerContact(AppUser u) {
        CleanerProfile p = cleaners.findById(u.getId()).orElseThrow();
        return new ContactResponse(u.getName(), u.getPhone(), u.getWhatsapp(), p.getContactMethod(), p.getContactFrom(),
                p.getContactTo());
    }

    private static ContactResponse clientContact(AppUser u) {
        return new ContactResponse(u.getName(), u.getPhone(), u.getWhatsapp(), null, null, null);
    }

    private LocationResponse location(Booking b) {
        String place = b.getLatitude() != null && b.getLongitude() != null ? b.getLatitude() + "," + b.getLongitude()
                : b.getAddress() + ", " + cities.findById(b.getCityCode()).orElseThrow().getNameHe();
        return new LocationResponse(b.getAddress(), b.getLatitude(), b.getLongitude(),
                "https://www.google.com/maps/search/?api=1&query=" + URLEncoder.encode(place, StandardCharsets.UTF_8));
    }
}
