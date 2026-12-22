package com.thietbi247.backend.service;

import com.thietbi247.backend.constant.ErrorCode;
import com.thietbi247.backend.dto.responsitory.NotificationCountResponse;
import com.thietbi247.backend.dto.responsitory.NotificationResponse;
import com.thietbi247.backend.entity.Notification;
import com.thietbi247.backend.exception.AppException;
import com.thietbi247.backend.mapper.NotificationMapper;
import com.thietbi247.backend.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

@Service
@Transactional
@RequiredArgsConstructor
public class NotificationService {
    private final NotificationRepository repository;
    private final CurrentUser currentUser;
    private final NotificationMapper mapper;

    @PreAuthorize("hasRole('ADMIN')")
    public List<NotificationResponse> getAll() {
        return responses(repository.findAll());
    }

    @PreAuthorize("hasRole('EMPLOYEE')")
    public void deleteNotification(String id) {
        var notice = repository.findByIdAndUser(id, currentUser.require())
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND));
        repository.delete(notice);
    }

    @PreAuthorize("hasRole('ADMIN')")
    public void deleteAll() {
        repository.deleteAll();
    }

    @PreAuthorize("hasRole('EMPLOYEE')")
    public List<NotificationResponse> myInfo() {
        var notifications = repository.findAllByUser(currentUser.require());
        // Dirty checking persists only this user's newly read notifications.
        notifications.forEach(notice -> notice.setRead(true));
        return responses(notifications);
    }

    @PreAuthorize("hasRole('EMPLOYEE')")
    public NotificationCountResponse countUnreadNotifications() {
        int count = repository.countByUserAndIsReadFalse(currentUser.require());
        return NotificationCountResponse.builder().count(count).build();
    }

    private List<NotificationResponse> responses(List<Notification> notifications) {
        return notifications.stream().map(mapper::toResponseNotificationResponse)
                .sorted(Comparator.comparing(NotificationResponse::getNotificationDate).reversed())
                .toList();
    }
}
