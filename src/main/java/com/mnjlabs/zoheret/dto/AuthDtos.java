package com.mnjlabs.zoheret.dto;

import jakarta.validation.constraints.*;

import com.mnjlabs.zoheret.domain.AppUser;
import com.mnjlabs.zoheret.domain.Role;
import com.mnjlabs.zoheret.domain.UiLanguage;

import java.util.UUID;

public final class AuthDtos {
    private AuthDtos() {
    }

    /** BCrypt reads 72 bytes at most, hence the upper limit. An empty WhatsApp means "same as the phone". */
    public record RegisterRequest(@NotNull Role role, @NotBlank @Size(max = 80) String name,
                                  @NotBlank @Size(max = 25) String phone, @Size(max = 25) String whatsapp,
                                  @NotBlank @Size(min = 8, max = 72) String password, @NotNull UiLanguage uiLanguage) {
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

    public record UpdateAccountRequest(@NotBlank @Size(max = 80) String name, @Size(max = 25) String whatsapp,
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
