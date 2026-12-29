package com.mnjlabs.zoheret.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Getter
@Setter
public class City {
    @Id
    private String code;
    private String nameHe;
    private String nameRu;
    private String nameEn;
    /** The user who added this city from the app; null for the built-in list. */
    private UUID addedBy;
    private Instant createdAt;
}
