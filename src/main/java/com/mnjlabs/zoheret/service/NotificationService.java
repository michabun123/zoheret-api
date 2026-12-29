package com.mnjlabs.zoheret.service;

import com.mnjlabs.zoheret.config.AppProperties;
import com.mnjlabs.zoheret.domain.Notification;
import com.mnjlabs.zoheret.domain.NotificationType;
import com.mnjlabs.zoheret.domain.PushSubscription;
import com.mnjlabs.zoheret.dto.NotificationDtos.*;
import com.mnjlabs.zoheret.exception.ApiException;
import com.mnjlabs.zoheret.exception.ErrorCode;
import com.mnjlabs.zoheret.repository.NotificationRepository;
import com.mnjlabs.zoheret.repository.PushSubscriptionRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.time.Clock;
import java.util.List;
import java.util.UUID;

/**
 * Saves notifications in the same transaction as the change that caused them; the push to the phone
 * follows after commit (see {@link PushSender}), so a push failure never loses a notification.
 */
@Service
public class NotificationService {
    private final NotificationRepository notifications;
    private final PushSubscriptionRepository subscriptions;
    private final ApplicationEventPublisher events;
    private final AppProperties.Push push;
    private final Clock clock;

    public NotificationService(NotificationRepository notifications, PushSubscriptionRepository subscriptions,
                               ApplicationEventPublisher events, AppProperties properties, Clock clock) {
        this.notifications = notifications;
        this.subscriptions = subscriptions;
        this.events = events;
        this.push = properties.push();
        this.clock = clock;
    }

    public record NotificationCreated(UUID userId, NotificationType type, UUID bookingId) {
    }

    @Transactional
    public void notify(UUID userId, NotificationType type, UUID bookingId) {
        Notification n = new Notification();
        n.setId(UUID.randomUUID());
        n.setUserId(userId);
        n.setType(type);
        n.setBookingId(bookingId);
        n.setCreatedAt(clock.instant());
        notifications.save(n);
        events.publishEvent(new NotificationCreated(userId, type, bookingId));
    }

    @Transactional(readOnly = true)
    public List<NotificationResponse> latest(UUID userId) {
        return notifications.findTop50ByUserIdOrderByCreatedAtDesc(userId).stream().map(NotificationResponse::of).toList();
    }

    @Transactional(readOnly = true)
    public UnreadCountResponse unread(UUID userId) {
        return new UnreadCountResponse(notifications.countByUserIdAndReadFalse(userId));
    }

    @Transactional
    public void markAllRead(UUID userId) {
        notifications.markAllRead(userId);
    }

    public PushConfigResponse pushConfig() {
        return new PushConfigResponse(push.enabled(), push.enabled() ? push.publicKey() : null);
    }

    @Transactional
    public void subscribe(UUID userId, PushSubscribeRequest request) {
        if (!isPushService(request.endpoint())) {
            throw new ApiException(ErrorCode.VALIDATION, "Unknown push service");
        }
        // The same browser may be used by another account later: the subscription moves to whoever is signed in
        PushSubscription s = subscriptions.findByEndpoint(request.endpoint()).orElseGet(() -> {
            PushSubscription created = new PushSubscription();
            created.setId(UUID.randomUUID());
            created.setEndpoint(request.endpoint());
            created.setCreatedAt(clock.instant());
            return created;
        });
        s.setUserId(userId);
        s.setP256dh(request.p256dh());
        s.setAuth(request.auth());
        subscriptions.save(s);
    }

    @Transactional
    public void unsubscribe(UUID userId, String endpoint) {
        subscriptions.deleteByUserIdAndEndpoint(userId, endpoint);
    }

    private boolean isPushService(String endpoint) {
        try {
            URI uri = URI.create(endpoint);
            String host = uri.getHost();
            return "https".equals(uri.getScheme()) && host != null && uri.getUserInfo() == null
                    && (uri.getPort() == -1 || uri.getPort() == 443)
                    && push.allowedHosts().stream().anyMatch(a -> host.equals(a) || host.endsWith("." + a));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
