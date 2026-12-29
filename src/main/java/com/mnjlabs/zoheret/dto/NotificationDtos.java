package com.mnjlabs.zoheret.dto;

import jakarta.validation.constraints.*;

import com.mnjlabs.zoheret.domain.Notification;
import com.mnjlabs.zoheret.domain.NotificationType;

import java.time.Instant;
import java.util.UUID;

public final class NotificationDtos {
    private NotificationDtos() {
    }

    public record NotificationResponse(UUID id, NotificationType type, UUID bookingId, boolean read, Instant createdAt) {
        public static NotificationResponse of(Notification n) {
            return new NotificationResponse(n.getId(), n.getType(), n.getBookingId(), n.isRead(), n.getCreatedAt());
        }
    }

    public record UnreadCountResponse(long unread) {
    }

    public record PushConfigResponse(boolean enabled, String publicKey) {
    }

    public record PushSubscribeRequest(@NotBlank @Size(max = 1000) String endpoint,
                                       @NotBlank @Size(max = 200) String p256dh,
                                       @NotBlank @Size(max = 100) String auth) {
    }

    public record PushUnsubscribeRequest(@NotBlank @Size(max = 1000) String endpoint) {
    }
}
