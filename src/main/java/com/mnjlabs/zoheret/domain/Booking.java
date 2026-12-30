package com.mnjlabs.zoheret.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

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
    @Version
    private long version;

    public VisitSeries series() {
        return new VisitSeries(startDate, startTime, durationMinutes, frequency);
    }

    public boolean involves(UUID userId) {
        return client.getId().equals(userId) || cleaner.getId().equals(userId);
    }
}
