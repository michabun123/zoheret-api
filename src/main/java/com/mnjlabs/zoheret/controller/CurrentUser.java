package com.mnjlabs.zoheret.controller;

import org.springframework.security.oauth2.jwt.Jwt;

import java.util.UUID;

final class CurrentUser {
    private CurrentUser() {
    }

    static UUID id(Jwt token) {
        return UUID.fromString(token.getSubject());
    }
}
