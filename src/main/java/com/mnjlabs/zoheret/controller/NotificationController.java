package com.mnjlabs.zoheret.controller;

import com.mnjlabs.zoheret.dto.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;

import com.mnjlabs.zoheret.dto.NotificationDtos.*;
import com.mnjlabs.zoheret.service.NotificationService;

import java.util.List;

import static com.mnjlabs.zoheret.controller.CurrentUser.id;

@RestController
@RequestMapping("/api/v1")
public class NotificationController {
    private final NotificationService notifications;

    public NotificationController(NotificationService notifications) {
        this.notifications = notifications;
    }

    @GetMapping("/notifications")
    public List<NotificationResponse> latest(@AuthenticationPrincipal Jwt token) {
        return notifications.latest(id(token));
    }

    @GetMapping("/notifications/unread-count")
    public UnreadCountResponse unread(@AuthenticationPrincipal Jwt token) {
        return notifications.unread(id(token));
    }

    @PostMapping("/notifications/read-all")
    public ApiResponse<Void> readAll(@AuthenticationPrincipal Jwt token) {
        notifications.markAllRead(id(token));
        return ApiResponse.ok("Marked as read", null);
    }

    @GetMapping("/push/config")
    public PushConfigResponse pushConfig() {
        return notifications.pushConfig();
    }

    @PostMapping("/push/subscriptions")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<Void> subscribe(@AuthenticationPrincipal Jwt token, @Valid @RequestBody PushSubscribeRequest request) {
        notifications.subscribe(id(token), request);
        return ApiResponse.ok("Subscribed", null);
    }

    @PostMapping("/push/unsubscribe")
    public ApiResponse<Void> unsubscribe(@AuthenticationPrincipal Jwt token, @Valid @RequestBody PushUnsubscribeRequest request) {
        notifications.unsubscribe(id(token), request.endpoint());
        return ApiResponse.ok("Unsubscribed", null);
    }
}
