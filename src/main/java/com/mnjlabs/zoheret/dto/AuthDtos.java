package com.mnjlabs.zoheret.dto;

import jakarta.validation.constraints.*;

import com.mnjlabs.zoheret.domain.AppUser;
import com.mnjlabs.zoheret.domain.Role;
import com.mnjlabs.zoheret.domain.UiLanguage;

import java.util.UUID;

public final class AuthDtos {
    private static final String CODE = "\\d{6}";

    private AuthDtos() {
    }

    public enum CodePurpose { REGISTER, RESET_PASSWORD }

    public record CodeRequest(@NotBlank @Size(max = 25) String phone, @NotNull CodePurpose purpose, @NotNull UiLanguage uiLanguage) {
        @Override
        public String toString() {
            return "CodeRequest[purpose=" + purpose + "]";
        }
    }

    /** testCode is filled in test mode only, when no message is really sent. */
    public record CodeResponse(String channel, int validMinutes, int resendAfterSeconds, String testCode) {
    }

    public record ResetPasswordRequest(@NotBlank @Size(max = 25) String phone, @NotNull @Pattern(regexp = CODE) String code,
                                       @NotBlank @Size(min = 4, max = 72) String password) {
        @Override
        public String toString() {
            return "ResetPasswordRequest[]";
        }
    }

    public record PhoneRequest(@NotBlank @Size(max = 25) String phone) {
        @Override
        public String toString() {
            return "PhoneRequest[]";
        }
    }

    public record PhoneResponse(boolean registered) {
    }

    public record AuthSettings(boolean smsTestMode) {
    }

    /**
     * BCrypt reads 72 bytes at most, hence the upper limit. An empty WhatsApp means "same as the phone".
     * The name may follow later, with the profile.
     */
    public record RegisterRequest(@NotNull Role role, @Size(max = 80) String name,
                                  @NotBlank @Size(max = 25) String phone, @Size(max = 25) String whatsapp,
                                  @NotBlank @Size(min = 4, max = 72) String password, @NotNull UiLanguage uiLanguage,
                                  @NotNull @Pattern(regexp = CODE) String code) {
        @Override
        public String toString() {
            return "RegisterRequest[role=" + role + "]";
        }
    }

    public record LoginRequest(@NotBlank @Size(max = 25) String phone, @NotBlank @Size(max = 72) String password) {
        @Override
        public String toString() {
            return "LoginRequest[]";
        }
    }

    /** An empty name keeps the current one. */
    public record UpdateAccountRequest(@Size(max = 80) String name, @Size(max = 25) String whatsapp,
                                       @NotNull UiLanguage uiLanguage) {
    }

    public record UserResponse(UUID id, Role role, String name, String phone, String whatsapp, UiLanguage uiLanguage) {
        public static UserResponse of(AppUser u) {
            return new UserResponse(u.getId(), u.getRole(), u.getName(), u.getPhone(), u.getWhatsapp(), u.getUiLanguage());
        }
    }

    public record SessionResponse(String token, UserResponse user) {
    }
}
