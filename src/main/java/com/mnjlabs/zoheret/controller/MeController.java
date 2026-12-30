package com.mnjlabs.zoheret.controller;

import com.mnjlabs.zoheret.dto.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;

import com.mnjlabs.zoheret.dto.AuthDtos.*;
import com.mnjlabs.zoheret.dto.CleanerDtos.*;
import com.mnjlabs.zoheret.dto.ClientDtos.ClientProfileDto;
import com.mnjlabs.zoheret.dto.RatingDtos.RatingSummary;
import com.mnjlabs.zoheret.service.*;

import java.time.LocalDate;

import static com.mnjlabs.zoheret.controller.CurrentUser.id;

/** Everything a signed-in person can see and change about themselves. */
@RestController
@RequestMapping("/api/v1/me")
public class MeController {
    private final AccountService accounts;
    private final CleanerService cleaners;
    private final ClientService clients;
    private final RatingService ratings;

    public MeController(AccountService accounts, CleanerService cleaners, ClientService clients,
                        RatingService ratings) {
        this.accounts = accounts;
        this.cleaners = cleaners;
        this.clients = clients;
        this.ratings = ratings;
    }

    @GetMapping
    public UserResponse me(@AuthenticationPrincipal Jwt token) {
        return accounts.get(id(token));
    }

    @PutMapping
    public ApiResponse<UserResponse> update(@AuthenticationPrincipal Jwt token, @Valid @RequestBody UpdateAccountRequest request) {
        return ApiResponse.ok("Saved", accounts.update(id(token), request));
    }

    @GetMapping("/rating")
    public RatingSummary rating(@AuthenticationPrincipal Jwt token) {
        return ratings.of(id(token));
    }

    @GetMapping("/cleaner-profile")
    @PreAuthorize("hasRole('CLEANER')")
    public CleanerProfileResponse cleanerProfile(@AuthenticationPrincipal Jwt token) {
        return cleaners.get(id(token));
    }

    @PutMapping("/cleaner-profile")
    @PreAuthorize("hasRole('CLEANER')")
    public ApiResponse<CleanerProfileResponse> updateCleaner(@AuthenticationPrincipal Jwt token,
                                                             @Valid @RequestBody CleanerProfileRequest request) {
        return ApiResponse.ok("Saved", cleaners.update(id(token), request));
    }

    @GetMapping("/calendar")
    @PreAuthorize("hasRole('CLEANER')")
    public CalendarResponse calendar(@AuthenticationPrincipal Jwt token, @RequestParam LocalDate from, @RequestParam LocalDate to) {
        return cleaners.calendar(id(token), from, to);
    }

    @PostMapping("/days-off")
    @PreAuthorize("hasRole('CLEANER')")
    public ApiResponse<Void> addDayOff(@AuthenticationPrincipal Jwt token, @Valid @RequestBody DayOffRequest request) {
        cleaners.addDayOff(id(token), request.day());
        return ApiResponse.ok("Saved", null);
    }

    @DeleteMapping("/days-off/{day}")
    @PreAuthorize("hasRole('CLEANER')")
    public ApiResponse<Void> removeDayOff(@AuthenticationPrincipal Jwt token, @PathVariable LocalDate day) {
        cleaners.removeDayOff(id(token), day);
        return ApiResponse.ok("Removed", null);
    }

    @GetMapping("/client-profile")
    @PreAuthorize("hasRole('CLIENT')")
    public ClientProfileDto clientProfile(@AuthenticationPrincipal Jwt token) {
        return clients.get(id(token));
    }

    @PutMapping("/client-profile")
    @PreAuthorize("hasRole('CLIENT')")
    public ApiResponse<ClientProfileDto> updateClient(@AuthenticationPrincipal Jwt token, @Valid @RequestBody ClientProfileDto request) {
        return ApiResponse.ok("Saved", clients.update(id(token), request));
    }
}
