package com.mnjlabs.zoheret.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Getter
@Setter
public class Notification {
    @Id
    private UUID id;
    private UUID userId;
    @Enumerated(EnumType.STRING)
    private NotificationType type;
    private UUID bookingId;
    @Column(name = "is_read")
    private boolean read;
    private Instant createdAt;
}
