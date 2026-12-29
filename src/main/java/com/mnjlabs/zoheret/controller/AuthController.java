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
