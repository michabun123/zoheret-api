package com.mnjlabs.zoheret.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.UUID;

@Entity
@Getter
@Setter
public class ClientProfile {
    @Id
    private UUID userId;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId
    @JoinColumn(name = "user_id")
    private AppUser user;

    private String cityCode;
    private String address = "";
    private Double latitude;
    private Double longitude;
    @Enumerated(EnumType.STRING)
    private DayOfWeek preferredDay;
    private LocalTime preferredTime;
    private Integer durationMinutes;
    @Enumerated(EnumType.STRING)
    private Frequency frequency;
}
