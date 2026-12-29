package com.mnjlabs.zoheret.service;

import com.mnjlabs.zoheret.repository.AppUserRepository;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** Refuses tokens from before a password reset, so a lost phone does not stay signed in. */
@Component
public class TokenStillValid implements OAuth2TokenValidator<Jwt> {
    private static final OAuth2TokenValidatorResult REFUSED =
            OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "The session has ended", null));

    private final AppUserRepository users;

    public TokenStillValid(AppUserRepository users) {
        this.users = users;
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt token) {
        return users.findTokensValidFrom(UUID.fromString(token.getSubject()))
                .filter(from -> token.getIssuedAt() != null && !token.getIssuedAt().isBefore(from))
                .map(from -> OAuth2TokenValidatorResult.success()).orElse(REFUSED);
    }
}
