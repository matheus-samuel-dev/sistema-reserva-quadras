package com.playspace.api.notification;

import com.playspace.api.common.NotFoundException;
import com.playspace.api.user.AppUser;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService {
    private final NotificationRepository notifications;

    public NotificationService(NotificationRepository notifications) {
        this.notifications = notifications;
    }

    @Transactional
    public Notification create(AppUser user, String title, String message, String type) {
        var notification = new Notification();
        notification.setUser(user);
        notification.setTitle(title);
        notification.setMessage(message);
        notification.setType(type);
        return notifications.save(notification);
    }

    @Transactional(readOnly = true)
    public List<NotificationResponse> list(Long userId) {
        return notifications.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(NotificationResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public long unreadCount(Long userId) {
        return notifications.countByUserIdAndReadFalse(userId);
    }

    @Transactional
    public NotificationResponse markRead(Long notificationId, Long userId) {
        var notification = notifications.findByIdAndUserId(notificationId, userId)
                .orElseThrow(() -> new NotFoundException("Notificação não encontrada."));
        notification.setRead(true);
        return NotificationResponse.from(notifications.save(notification));
    }

    @Transactional
    public NotificationsReadResponse markAllRead(Long userId) {
        var updated = notifications.markAllAsRead(userId, OffsetDateTime.now());
        return new NotificationsReadResponse(updated);
    }

    @Transactional
    public void clear(Long userId) {
        notifications.deleteAllByUserId(userId);
    }
}
