package com.mnjlabs.zoheret.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/** One browser or phone that agreed to receive push notifications. */
@Entity
@Getter
@Setter
public class PushSubscription {
    @Id
    private UUID id;
    private UUID userId;
    private String endpoint;
    private String p256dh;
    private String auth;
    private Instant createdAt;
}
