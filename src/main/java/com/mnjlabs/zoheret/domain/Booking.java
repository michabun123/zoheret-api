package com.mnjlabs.zoheret.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

/** A client's request to one cleaning lady; once accepted it is an agreed visit (or a repeating one). */
@Entity
@Getter
@Setter
public class Booking {
    @Id
    private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private AppUser client;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private AppUser cleaner;
    private String cityCode;
    /** Empty until the client gives it; required once the cleaning lady agreed. */
    private String address;
    private Double latitude;
    private Double longitude;
    private LocalDate startDate;
    private LocalTime startTime;
    private int durationMinutes;
    @Enumerated(EnumType.STRING)
    private Frequency frequency;
    private String note;
    /** Prices are copied when the request is sent, so later profile changes do not alter it. */
    private int pricePerHour;
    private int transportPrice;
    @Enumerated(EnumType.STRING)
    private BookingStatus status;
    private Instant createdAt;
    private Instant updatedAt;
    /** Empty while she has not agreed; kept after a cancellation. */
    private Instant acceptedAt;
    @Version
    private long version;

    public VisitSeries series() {
        return new VisitSeries(startDate, startTime, durationMinutes, frequency);
    }

    /** A visit took place: it was agreed, its end has passed, and it was not cancelled before that. */
    public boolean firstVisitDone(Clock clock) {
        Instant end = startDate.atTime(startTime).plusMinutes(durationMinutes).atZone(clock.getZone()).toInstant();
        boolean cancelledBefore = status == BookingStatus.CANCELLED && updatedAt.isBefore(end);
        return acceptedAt != null && !cancelledBefore && !clock.instant().isBefore(end);
    }

    public boolean involves(UUID userId) {
        return client.getId().equals(userId) || cleaner.getId().equals(userId);
    }
}
