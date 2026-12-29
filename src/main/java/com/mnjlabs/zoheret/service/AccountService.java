package com.mnjlabs.zoheret.service;

import com.mnjlabs.zoheret.config.AppProperties;
import com.mnjlabs.zoheret.domain.*;
import com.mnjlabs.zoheret.dto.AuthDtos.*;
import com.mnjlabs.zoheret.exception.ApiException;
import com.mnjlabs.zoheret.exception.ErrorCode;
import com.mnjlabs.zoheret.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

@Service
public class AccountService {
    private static final Logger log = LoggerFactory.getLogger(AccountService.class);

    private final AppUserRepository users;
    private final CleanerProfileRepository cleaners;
    private final ClientProfileRepository clients;
    private final PasswordEncoder passwords;
    private final JwtEncoder tokens;
    private final LoginAttempts attempts;
    private final AppProperties properties;
    private final Clock clock;
    /** Compared when the phone is unknown, so the answer takes the same time either way. */
    private final String dummyHash;

    public AccountService(AppUserRepository users, CleanerProfileRepository cleaners, ClientProfileRepository clients,
                          PasswordEncoder passwords, JwtEncoder tokens, LoginAttempts attempts,
                          AppProperties properties, Clock clock) {
        this.users = users;
        this.cleaners = cleaners;
        this.clients = clients;
        this.passwords = passwords;
        this.tokens = tokens;
        this.attempts = attempts;
        this.properties = properties;
        this.clock = clock;
        this.dummyHash = passwords.encode(UUID.randomUUID().toString());
    }

    @Transactional
    public SessionResponse register(RegisterRequest request) {
        String phone = Phones.normalize(request.phone());
        if (users.existsByPhone(phone)) {
            throw new ApiException(ErrorCode.PHONE_TAKEN, "This phone number is already registered");
        }
        AppUser user = new AppUser();
        user.setId(UUID.randomUUID());
        user.setRole(request.role());
        user.setName(request.name().strip());
        user.setPhone(phone);
        user.setWhatsapp(Phones.normalizeOr(request.whatsapp(), phone));
        user.setPasswordHash(passwords.encode(request.password()));
        user.setUiLanguage(request.uiLanguage());
        user.setCreatedAt(clock.instant());
        user = users.save(user);
        if (user.getRole() == Role.CLEANER) {
            CleanerProfile profile = new CleanerProfile();
            profile.setUser(user);
            cleaners.save(profile);
        } else {
            ClientProfile profile = new ClientProfile();
            profile.setUser(user);
            clients.save(profile);
        }
        log.info("Registered {} {}", user.getRole(), user.getId());
        return session(user);
    }

    @Transactional(readOnly = true)
    public SessionResponse login(LoginRequest request) {
        String phone = Phones.normalize(request.phone());
        if (attempts.blocked(phone)) {
            throw new ApiException(ErrorCode.RATE_LIMITED, "Too many wrong passwords, try again in 15 minutes");
        }
        AppUser user = users.findByPhone(phone).orElse(null);
        boolean matches = passwords.matches(request.password(), user == null ? dummyHash : user.getPasswordHash());
        if (user == null || !matches) {
            attempts.failed(phone);
            throw new ApiException(ErrorCode.BAD_CREDENTIALS, "Wrong phone number or password");
        }
        attempts.succeeded(phone);
        return session(user);
    }

    @Transactional(readOnly = true)
    public UserResponse get(UUID userId) {
        return UserResponse.of(find(userId));
    }

    @Transactional
    public UserResponse update(UUID userId, UpdateAccountRequest request) {
        AppUser user = find(userId);
        user.setName(request.name().strip());
        user.setWhatsapp(Phones.normalizeOr(request.whatsapp(), user.getPhone()));
        user.setUiLanguage(request.uiLanguage());
        return UserResponse.of(user);
    }

    private AppUser find(UUID userId) {
        return users.findById(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "This account no longer exists"));
    }

    private SessionResponse session(AppUser user) {
        Instant now = clock.instant();
        JwtClaimsSet claims = JwtClaimsSet.builder().subject(user.getId().toString()).claim("role", user.getRole().name())
                .issuedAt(now).expiresAt(now.plus(properties.jwt().ttl())).build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = tokens.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new SessionResponse(token, UserResponse.of(user));
    }
}
