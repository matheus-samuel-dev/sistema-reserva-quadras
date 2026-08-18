package com.playspace.api.notification;

import com.playspace.api.security.CurrentUserService;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {
    private final NotificationService notifications;
    private final CurrentUserService currentUser;

    public NotificationController(NotificationService notifications, CurrentUserService currentUser) {
        this.notifications = notifications;
        this.currentUser = currentUser;
    }

    @GetMapping
    List<NotificationResponse> list() {
        return notifications.list(currentUser.user().getId());
    }

    @GetMapping("/unread-count")
    long unreadCount() {
        return notifications.unreadCount(currentUser.user().getId());
    }

    @PutMapping("/{id}/read")
    NotificationResponse markRead(@PathVariable Long id) {
        return notifications.markRead(id, currentUser.user().getId());
    }

    @PutMapping("/read-all")
    NotificationsReadResponse markAllRead() {
        return notifications.markAllRead(currentUser.user().getId());
    }

    @DeleteMapping
    void clear() {
        notifications.clear(currentUser.user().getId());
    }
}
