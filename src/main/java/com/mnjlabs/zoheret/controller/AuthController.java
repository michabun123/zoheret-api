package com.mnjlabs.zoheret.controller;

import com.mnjlabs.zoheret.dto.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import com.mnjlabs.zoheret.dto.AuthDtos.*;
import com.mnjlabs.zoheret.service.AccountService;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AccountService accounts;

    public AuthController(AccountService accounts) {
        this.accounts = accounts;
    }

    /** Tells tools such as the demo script whether codes are real messages. */
    @GetMapping("/settings")
    public AuthSettings settings() {
        return accounts.settings();
    }

    /** POST, so phone numbers stay out of addresses and access logs, and the request limits apply. */
    @PostMapping("/phone")
    public ApiResponse<PhoneResponse> checkPhone(@Valid @RequestBody PhoneRequest request) {
        return ApiResponse.ok("Checked", accounts.checkPhone(request));
    }

    @PostMapping("/codes")
    public ApiResponse<CodeResponse> sendCode(@Valid @RequestBody CodeRequest request) {
        return ApiResponse.ok("Code sent", accounts.sendCode(request));
    }

    @PostMapping("/password-reset")
    public ApiResponse<SessionResponse> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        return ApiResponse.ok("Password changed", accounts.resetPassword(request));
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<SessionResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ApiResponse.ok("Registered", accounts.register(request));
    }

    @PostMapping("/login")
    public ApiResponse<SessionResponse> login(@Valid @RequestBody LoginRequest request) {
        return ApiResponse.ok("Signed in", accounts.login(request));
    }
}
