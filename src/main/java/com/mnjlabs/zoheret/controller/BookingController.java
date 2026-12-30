package com.mnjlabs.zoheret.controller;

import com.mnjlabs.zoheret.dto.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;

import com.mnjlabs.zoheret.dto.BookingDtos.*;
import com.mnjlabs.zoheret.dto.RatingDtos.RatingRequest;
import com.mnjlabs.zoheret.service.BookingService;

import java.util.List;
import java.util.UUID;

import static com.mnjlabs.zoheret.controller.CurrentUser.id;

@RestController
@RequestMapping("/api/v1/bookings")
public class BookingController {
    private final BookingService bookings;

    public BookingController(BookingService bookings) {
        this.bookings = bookings;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('CLIENT')")
    public ApiResponse<BookingResponse> request(@AuthenticationPrincipal Jwt token, @Valid @RequestBody BookingRequest request) {
        return ApiResponse.ok("Request sent", bookings.request(id(token), request));
    }

    @GetMapping
    public List<BookingResponse> list(@AuthenticationPrincipal Jwt token) {
        return bookings.list(id(token));
    }

    @GetMapping("/{bookingId}")
    public BookingResponse get(@AuthenticationPrincipal Jwt token, @PathVariable UUID bookingId) {
        return bookings.get(id(token), bookingId);
    }

    @PostMapping("/{bookingId}/accept")
    @PreAuthorize("hasRole('CLEANER')")
    public ApiResponse<BookingResponse> accept(@AuthenticationPrincipal Jwt token, @PathVariable UUID bookingId) {
        return ApiResponse.ok("Accepted", bookings.accept(id(token), bookingId));
    }

    @PostMapping("/{bookingId}/decline")
    @PreAuthorize("hasRole('CLEANER')")
    public ApiResponse<BookingResponse> decline(@AuthenticationPrincipal Jwt token, @PathVariable UUID bookingId) {
        return ApiResponse.ok("Declined", bookings.decline(id(token), bookingId));
    }

    @PutMapping("/{bookingId}/address")
    @PreAuthorize("hasRole('CLIENT')")
    public ApiResponse<BookingResponse> address(@AuthenticationPrincipal Jwt token, @PathVariable UUID bookingId,
                                                @Valid @RequestBody AddressRequest request) {
        return ApiResponse.ok("Address saved", bookings.setAddress(id(token), bookingId, request));
    }

    /** Stars for the other side; sending again changes them. */
    @PutMapping("/{bookingId}/rating")
    public ApiResponse<BookingResponse> rate(@AuthenticationPrincipal Jwt token, @PathVariable UUID bookingId,
                                             @Valid @RequestBody RatingRequest request) {
        return ApiResponse.ok("Rating saved", bookings.rate(id(token), bookingId, request.stars()));
    }

    @PostMapping("/{bookingId}/cancel")
    public ApiResponse<BookingResponse> cancel(@AuthenticationPrincipal Jwt token, @PathVariable UUID bookingId) {
        return ApiResponse.ok("Cancelled", bookings.cancel(id(token), bookingId));
    }
}
