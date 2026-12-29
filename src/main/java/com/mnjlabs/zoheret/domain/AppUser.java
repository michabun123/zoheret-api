package com.mnjlabs.zoheret.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Getter
@Setter
public class AppUser {
    @Id
    private UUID id;
    @Enumerated(EnumType.STRING)
    private Role role;
    private String name;
    private String phone;
    private String whatsapp;
    private String passwordHash;
    @Enumerated(EnumType.STRING)
    private UiLanguage uiLanguage;
    private Instant createdAt;
}
