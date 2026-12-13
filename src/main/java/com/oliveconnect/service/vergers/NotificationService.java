package com.oliveconnect.service.vergers;

import com.oliveconnect.entity.vergers.Notification;
import com.oliveconnect.exception.AccesRefuseException;
import com.oliveconnect.exception.RessourceIntrouvableException;
import com.oliveconnect.repository.vergers.NotificationRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Shared across every domain, per the team's own planning doc: "Dev2 crée un
 * NotificationService partagé dès la semaine 1, que Dev1 et Dev3 appellent
 * pour déclencher leurs notifications." Any Service in this project that
 * needs to notify a user -- regardless of which domain it lives in -- calls
 * envoyer(...) here; nobody else writes to the notifications collection
 * directly.
 */
@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;

    public NotificationService(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    public Notification envoyer(String utilisateurId, String titre, String message, String alerteId) {
        Notification notification = new Notification();
        notification.setUtilisateurId(utilisateurId);
        notification.setTitre(titre);
        notification.setMessage(message);
        notification.setDateEnvoi(LocalDateTime.now());
        notification.setLu(false);
        notification.setAlerteId(alerteId);
        return notificationRepository.save(notification);
    }

    public List<Notification> listerPourUtilisateur(String utilisateurId) {
        return notificationRepository.findByUtilisateurIdOrderByDateEnvoiDesc(utilisateurId);
    }

    public List<Notification> listerNonLues(String utilisateurId) {
        return notificationRepository.findByUtilisateurIdAndLuOrderByDateEnvoiDesc(utilisateurId, false);
    }

    public long compterNonLues(String utilisateurId) {
        return notificationRepository.countByUtilisateurIdAndLuFalse(utilisateurId);
    }

    /**
     * utilisateurId added now that this is reachable through the Controller
     * layer (step 19): without checking ownership, any authenticated user
     * could mark anyone else's notification as read just by guessing its id.
     */
    public Notification marquerCommeLue(String id, String utilisateurId) {
        Notification notification = notificationRepository.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Notification introuvable: " + id));
        if (!notification.getUtilisateurId().equals(utilisateurId)) {
            throw new AccesRefuseException("Cette notification n'appartient pas à cet utilisateur.");
        }
        notification.setLu(true);
        return notificationRepository.save(notification);
    }
}
