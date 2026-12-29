package com.mnjlabs.zoheret.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Entity
@Getter
@Setter
public class CleanerProfile {
    @Id
    private UUID userId;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId
    @JoinColumn(name = "user_id")
    private AppUser user;

    private String about = "";
    @Enumerated(EnumType.STRING)
    private ContactMethod contactMethod = ContactMethod.WHATSAPP;
    private LocalTime contactFrom = LocalTime.of(8, 0);
    private LocalTime contactTo = LocalTime.of(20, 0);
    /** Hidden profiles do not appear in search and get no new requests. */
    private boolean visible = true;

    @ElementCollection
    @CollectionTable(name = "cleaner_language", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "language")
    @Enumerated(EnumType.STRING)
    private Set<Language> languages = new HashSet<>();

    @ElementCollection
    @CollectionTable(name = "cleaner_city", joinColumns = @JoinColumn(name = "user_id"))
    private Set<CityPrice> cities = new HashSet<>();

    @ElementCollection
    @CollectionTable(name = "cleaner_work_day", joinColumns = @JoinColumn(name = "user_id"))
    private Set<WorkDay> workDays = new HashSet<>();

    @ElementCollection
    @CollectionTable(name = "cleaner_day_off", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "day")
    private Set<LocalDate> daysOff = new HashSet<>();

    public Optional<CityPrice> priceIn(String cityCode) {
        return cities.stream().filter(c -> c.cityCode().equals(cityCode)).findFirst();
    }

    /** Whether the calendar allows the visit; other bookings are checked separately. */
    public boolean worksAt(VisitSeries visit) {
        return !daysOff.contains(visit.startDate()) && workDays.stream().anyMatch(d -> d.covers(visit));
    }
}
