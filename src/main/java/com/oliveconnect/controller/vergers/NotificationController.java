package com.oliveconnect.controller.vergers;

import com.oliveconnect.entity.vergers.Notification;
import com.oliveconnect.security.UtilisateurAuthentifie;
import com.oliveconnect.service.vergers.NotificationService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * Open to any authenticated profile -- every one of the six roles can
 * receive notifications (NotificationService is the shared sink every other
 * domain's Service writes to, see its own class comment). No envoyer()
 * endpoint here on purpose: every notification is triggered by a business
 * event inside some other Service, never created directly by a client.
 */
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping("/moi")
    public List<NotificationReponse> mesNotifications(@AuthenticationPrincipal UtilisateurAuthentifie principal) {
        return notificationService.listerPourUtilisateur(principal.id()).stream().map(NotificationReponse::depuis).toList();
    }

    @GetMapping("/moi/non-lues")
    public List<NotificationReponse> mesNotificationsNonLues(@AuthenticationPrincipal UtilisateurAuthentifie principal) {
        return notificationService.listerNonLues(principal.id()).stream().map(NotificationReponse::depuis).toList();
    }

    @GetMapping("/moi/non-lues/compte")
    public Map<String, Long> compterMesNonLues(@AuthenticationPrincipal UtilisateurAuthentifie principal) {
        return Map.of("nonLues", notificationService.compterNonLues(principal.id()));
    }

    @PutMapping("/{id}/lue")
    public NotificationReponse marquerCommeLue(@AuthenticationPrincipal UtilisateurAuthentifie principal, @PathVariable String id) {
        Notification notification = notificationService.marquerCommeLue(id, principal.id());
        return NotificationReponse.depuis(notification);
    }
}
