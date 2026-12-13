package com.oliveconnect.repository.vergers;

import com.oliveconnect.entity.vergers.Notification;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface NotificationRepository extends MongoRepository<Notification, String> {

    /** "Mes notifications", newest first — uses the utilisateur_dateEnvoi_idx compound index. */
    List<Notification> findByUtilisateurIdOrderByDateEnvoiDesc(String utilisateurId);

    /** Filtered inbox view — uses the utilisateur_lu_idx compound index. */
    List<Notification> findByUtilisateurIdAndLuOrderByDateEnvoiDesc(String utilisateurId, Boolean lu);

    /** Unread-count badge, without fetching the notifications themselves. */
    long countByUtilisateurIdAndLuFalse(String utilisateurId);
}
