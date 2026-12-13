package com.oliveconnect.service.pressoirs;

import com.oliveconnect.entity.planification.Tournee;
import com.oliveconnect.entity.utilisateurs.ResponsableCollecte;
import com.oliveconnect.repository.utilisateurs.UtilisateurRepository;
import com.oliveconnect.service.vergers.NotificationService;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.stream.Collectors;

import com.oliveconnect.entity.enums.StatutPressoir;
import com.oliveconnect.entity.pressoirs.Pressoir;
import com.oliveconnect.exception.AccesRefuseException;
import com.oliveconnect.exception.ConflitMetierException;
import com.oliveconnect.exception.RessourceIntrouvableException;
import com.oliveconnect.repository.pressoirs.PressoirRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class PressoirService {

    private final PressoirRepository pressoirRepository;
    private final CapacitePressoirService capacitePressoirService;
    private final UtilisateurRepository utilisateurRepository;
    private final NotificationService notificationService;

    public PressoirService(PressoirRepository pressoirRepository, CapacitePressoirService capacitePressoirService,
                           UtilisateurRepository utilisateurRepository, NotificationService notificationService) {
        this.pressoirRepository = pressoirRepository;
        this.capacitePressoirService = capacitePressoirService;
        this.utilisateurRepository = utilisateurRepository;
        this.notificationService = notificationService;
    }

    /**
     * AD05 "Gérer les référentiels" -- pressoirs are reference data set up
     * by an Administrateur. Pre-checks the 1-1 responsableId constraint
     * (same reasoning as CompteService's email pre-check in step 12: the
     * unique index would catch it anyway, but a clear error here beats a
     * raw DuplicateKeyException for a relationship this central).
     */
    public Pressoir creerPressoir(String nom, String location, String adresse, Double capaciteTotale, String responsableId) {
        if (pressoirRepository.findByResponsableId(responsableId).isPresent()) {
            throw new ConflitMetierException("Ce responsable gère déjà un pressoir: " + responsableId);
        }
        Pressoir pressoir = new Pressoir();
        pressoir.setNom(nom);
        pressoir.setLocation(location);
        pressoir.setAdresse(adresse);
        pressoir.setCapaciteTotale(capaciteTotale);
        pressoir.setStatutPressoir(StatutPressoir.DISPONIBLE);
        pressoir.setResponsableId(responsableId);
        return pressoirRepository.save(pressoir);
    }

    /** RP01 "Accéder à l'espace du pressoir". */
    public Optional<Pressoir> trouverParResponsable(String responsableId) {
        return pressoirRepository.findByResponsableId(responsableId);
    }

    /** Which pressoirs currently have capacity -- checked when a ResponsableCollecte plans a tournee. */
    public List<Pressoir> listerParStatut(StatutPressoir statut) {
        return pressoirRepository.findByStatutPressoir(statut);
    }

    /** RP08/RP09 "Communiquer/Mettre à jour la capacité disponible" (diagram: actualiserCapacite()). */
    public Pressoir actualiserCapacite(String id, String responsableId, Double nouvelleCapaciteTotale, StatutPressoir nouveauStatut) {
        return actualiserCapacite(id, responsableId, nouvelleCapaciteTotale, nouveauStatut, null);
    }

    /**
     * RP09 "Mettre à jour la capacité" + RP08 "Communiquer la capacité disponible":
     * when the daily capacity, the status or the note changes, every responsable
     * collecte is told, with the tournées already heading to the pressoir when it
     * closes (they have to send them elsewhere).
     */
    public Pressoir actualiserCapacite(String id, String responsableId, Double nouvelleCapaciteTotale,
                                       StatutPressoir nouveauStatut, String commentaire) {
        Pressoir pressoir = trouverOuEchouer(id);
        exigerResponsable(pressoir, responsableId);
        String note = commentaire == null || commentaire.isBlank() ? null : commentaire.trim();
        boolean change = !Objects.equals(pressoir.getCapaciteTotale(), nouvelleCapaciteTotale)
                || pressoir.getStatutPressoir() != nouveauStatut || !Objects.equals(pressoir.getCommentaireCapacite(), note);
        StatutPressoir ancienStatut = pressoir.getStatutPressoir();
        pressoir.setCapaciteTotale(nouvelleCapaciteTotale);
        pressoir.setStatutPressoir(nouveauStatut);
        pressoir.setCommentaireCapacite(note);
        pressoir.setDateMiseAJourCapacite(LocalDateTime.now());
        Pressoir sauvegarde = pressoirRepository.save(pressoir);
        if (change) {
            communiquerCapacite(sauvegarde, ancienStatut);
        }
        return sauvegarde;
    }

    private void communiquerCapacite(Pressoir pressoir, StatutPressoir ancienStatut) {
        StringBuilder message = new StringBuilder(pressoir.getNom()).append(" : ");
        if (pressoir.getStatutPressoir() == StatutPressoir.INDISPONIBLE) {
            message.append("indisponible, il ne peut plus recevoir de livraison.");
            List<Tournee> impactees = capacitePressoirService.tourneesAVenir(pressoir.getId(), LocalDate.now());
            if (!impactees.isEmpty()) {
                message.append(" ").append(impactees.size()).append(" tournée(s) prévue(s) vers ce pressoir (")
                        .append(impactees.stream().map(t -> String.valueOf(t.getDatePrevue())).distinct()
                                .collect(Collectors.joining(", ")))
                        .append(") doivent être réorientées.");
            }
        } else {
            CapacitePressoirService.CapaciteJour aujourdhui = capacitePressoirService.capaciteAu(pressoir, LocalDate.now());
            message.append(pressoir.getStatutPressoir() == StatutPressoir.OCCUPE ? "occupé" : "disponible")
                    .append(", capacité ").append(kg(aujourdhui.capacite())).append("/jour, encore ")
                    .append(kg(aujourdhui.disponible())).append(" disponibles aujourd'hui.");
            if (ancienStatut == StatutPressoir.INDISPONIBLE) {
                message.append(" Le pressoir reçoit de nouveau des livraisons.");
            }
        }
        if (pressoir.getCommentaireCapacite() != null) {
            message.append(" Note : ").append(pressoir.getCommentaireCapacite());
        }
        utilisateurRepository.findActifsParClasse(ResponsableCollecte.class.getName())
                .forEach(rc -> notificationService.envoyer(rc.getId(), "Capacité du pressoir mise à jour", message.toString(), null));
    }

    /** Package-private: used by ReceptionService to validate pressoir ownership without duplicating the lookup. */
    Pressoir trouverOuEchouer(String id) {
        return pressoirRepository.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Pressoir introuvable: " + id));
    }

    private void exigerResponsable(Pressoir pressoir, String responsableId) {
        if (!pressoir.getResponsableId().equals(responsableId)) {
            throw new AccesRefuseException("Ce pressoir n'est pas géré par ce responsable.");
        }
    }

    private static String kg(double valeur) {
        return String.format(java.util.Locale.FRANCE, "%,d kg", Math.round(valeur));
    }
}
