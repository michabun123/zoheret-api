package com.mnjlabs.zoheret.domain;

import com.mnjlabs.zoheret.exception.ApiException;
import com.mnjlabs.zoheret.exception.ErrorCode;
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
    /** Older sign-in tokens are refused. Whole seconds, like the time inside a token. */
    private Instant tokensValidFrom;

    /** Registration asks for the phone only; the other side must see a name from the first contact on. */
    public void requireName() {
        if (name.isBlank()) {
            throw new ApiException(ErrorCode.NAME_MISSING, "Fill in your name in the profile first");
        }
    }
}
