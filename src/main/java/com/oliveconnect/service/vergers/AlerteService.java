package com.oliveconnect.service.vergers;

import com.oliveconnect.entity.enums.StatutAlerte;
import com.oliveconnect.entity.enums.TypeAlerte;
import com.oliveconnect.entity.vergers.Alerte;
import com.oliveconnect.entity.vergers.Verger;
import com.oliveconnect.exception.AccesRefuseException;
import com.oliveconnect.exception.ConflitMetierException;
import com.oliveconnect.exception.RequeteInvalideException;
import com.oliveconnect.exception.RessourceIntrouvableException;
import com.oliveconnect.repository.vergers.AlerteRepository;
import com.oliveconnect.repository.vergers.VergerRepository;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class AlerteService {

    private final AlerteRepository alerteRepository;
    private final VergerRepository vergerRepository;
    private final NotificationService notificationService;

    public AlerteService(AlerteRepository alerteRepository, VergerRepository vergerRepository,
                          NotificationService notificationService) {
        this.alerteRepository = alerteRepository;
        this.vergerRepository = vergerRepository;
        this.notificationService = notificationService;
    }

    /** A06 "Signaler la maturité". localisation is nullable -- see Alerte.java (falls back to the verger's own position). */
    public Alerte signalerMaturite(String agriculteurId, String vergerId, String description, GeoJsonPoint localisation) {
        return signaler(agriculteurId, vergerId, TypeAlerte.MATURITE, description, localisation);
    }

    /** A07 "Signaler un problème" (pluie, ravageur, incident). */
    public Alerte signalerProbleme(String agriculteurId, String vergerId, TypeAlerte type, String description, GeoJsonPoint localisation) {
        if (type == TypeAlerte.MATURITE) {
            throw new RequeteInvalideException("Utilisez signalerMaturite(...) pour un signalement de maturité.");
        }
        return signaler(agriculteurId, vergerId, type, description, localisation);
    }

    /**
     * System-generated alert -- e.g. a CapteurMaturite's reading crossing a
     * threshold during a periodic import (step 16's ImportService). No
     * agriculteur ownership check here on purpose: nobody "signaled" this
     * themselves, the system did, so there's no agriculteurId to check it
     * against.
     */
    public Alerte signalerAutomatiquement(String vergerId, TypeAlerte type, String description) {
        vergerRepository.findById(vergerId)
                .orElseThrow(() -> new RessourceIntrouvableException("Verger introuvable: " + vergerId));
        return creerAlerte(vergerId, type, description, null);
    }

    /** Backs RC06 "Traiter les alertes terrain". */
    public List<Alerte> listerNouvelles() {
        return alerteRepository.findByStatutAlerte(StatutAlerte.NOUVELLE);
    }

    public List<Alerte> listerPourVerger(String vergerId) {
        return alerteRepository.findByVergerId(vergerId);
    }

    public Alerte prendreEnCharge(String id, String responsableCollecteId) {
        Alerte alerte = trouverOuEchouer(id);
        if (alerte.getStatutAlerte() != StatutAlerte.NOUVELLE) {
            throw new ConflitMetierException("Cette alerte est déjà prise en charge.");
        }
        alerte.setResponsableCollecteId(responsableCollecteId);
        alerte.setStatutAlerte(StatutAlerte.EN_COURS);
        return alerteRepository.save(alerte);
    }

    /** Closing it notifies the Agriculteur who owns the verger -- not transactional: a missed notification isn't a broken data model, just a UX gap. */
    public Alerte cloturer(String id) {
        Alerte alerte = trouverOuEchouer(id);
        if (alerte.getStatutAlerte() != StatutAlerte.EN_COURS) {
            throw new ConflitMetierException("Cette alerte doit être prise en charge avant d'être clôturée.");
        }
        alerte.setStatutAlerte(StatutAlerte.TRAITEE);
        Alerte sauvegardee = alerteRepository.save(alerte);

        vergerRepository.findById(alerte.getVergerId()).ifPresent(verger ->
                notificationService.envoyer(verger.getAgriculteurId(), "Alerte traitée",
                        "Votre signalement sur le verger \"" + verger.getNom() + "\" a été traité.", alerte.getId()));

        return sauvegardee;
    }

    private Alerte signaler(String agriculteurId, String vergerId, TypeAlerte type, String description, GeoJsonPoint localisation) {
        Verger verger = vergerRepository.findById(vergerId)
                .orElseThrow(() -> new RessourceIntrouvableException("Verger introuvable: " + vergerId));
        if (!verger.getAgriculteurId().equals(agriculteurId)) {
            throw new AccesRefuseException("Ce verger n'appartient pas à cet agriculteur.");
        }
        return creerAlerte(vergerId, type, description, localisation);
    }

    /** Shared by signaler(...) and signalerAutomatiquement(...): construction only, no ownership check -- callers decide if one's needed. */
    private Alerte creerAlerte(String vergerId, TypeAlerte type, String description, GeoJsonPoint localisation) {
        Alerte alerte = new Alerte();
        alerte.setVergerId(vergerId);
        alerte.setTypeAlerte(type);
        alerte.setDescription(description);
        alerte.setDateSignalement(LocalDateTime.now());
        alerte.setStatutAlerte(StatutAlerte.NOUVELLE);
        alerte.setLocalisation(localisation);
        return alerteRepository.save(alerte);
    }

    private Alerte trouverOuEchouer(String id) {
        return alerteRepository.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Alerte introuvable: " + id));
    }
}
