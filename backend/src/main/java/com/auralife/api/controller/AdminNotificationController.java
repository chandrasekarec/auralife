package com.auralife.api.controller;

import com.auralife.api.dto.AdminNotificationDeliveryResponse;
import com.auralife.api.dto.PageResponse;
import com.auralife.api.service.NotificationService;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/admin/notifications")
public class AdminNotificationController {
    private final NotificationService notificationService;

    public AdminNotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public PageResponse<AdminNotificationDeliveryResponse> list(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return PageResponse.from(notificationService.list(page, size)
            .map(AdminNotificationDeliveryResponse::from));
    }

    @PostMapping("/{notificationId}/retry")
    public AdminNotificationDeliveryResponse retry(@PathVariable UUID notificationId) {
        try {
            notificationService.retry(notificationId);
            return AdminNotificationDeliveryResponse.from(notificationService.get(notificationId));
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, exception.getMessage());
        } catch (IllegalStateException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, exception.getMessage());
        }
    }
}
