package com.oliveconnect.controller.vergers;

import com.oliveconnect.entity.vergers.Notification;

import java.time.LocalDateTime;

public record NotificationReponse(String id, String titre, String message, LocalDateTime dateEnvoi, Boolean lu, String alerteId) {

    public static NotificationReponse depuis(Notification notification) {
        return new NotificationReponse(notification.getId(), notification.getTitre(), notification.getMessage(),
                notification.getDateEnvoi(), notification.getLu(), notification.getAlerteId());
    }
}
