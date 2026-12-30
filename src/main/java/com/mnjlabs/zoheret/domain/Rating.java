package com.mnjlabs.zoheret.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/** Stars one side of a booking gave the other. One for each side and booking; it can be changed. */
@Entity
@Getter
@Setter
public class Rating {
    @Id
    private UUID id;
    private UUID bookingId;
    private UUID authorId;
    private UUID subjectId;
    private short stars;
    private Instant updatedAt;
}
