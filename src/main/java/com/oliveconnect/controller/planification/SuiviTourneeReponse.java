package com.oliveconnect.controller.planification;

import com.oliveconnect.entity.enums.StatutAffectation;
import com.oliveconnect.entity.enums.StatutCollecte;
import com.oliveconnect.entity.enums.StatutTournee;
import com.oliveconnect.entity.enums.StatutVerger;
import com.oliveconnect.entity.enums.TypeRecolte;
import com.oliveconnect.entity.planification.Benne;
import com.oliveconnect.entity.planification.Equipement;
import com.oliveconnect.entity.planification.Ouvrier;
import com.oliveconnect.entity.planification.PointAvancement;
import com.oliveconnect.entity.planification.Ressource;
import com.oliveconnect.entity.planification.Tournee;
import com.oliveconnect.entity.planification.Tracteur;
import com.oliveconnect.entity.utilisateurs.Agriculteur;
import com.oliveconnect.entity.utilisateurs.Utilisateur;
import com.oliveconnect.service.planification.SuiviTourneeService;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * A tournée as followed on the ground: CE03/CE04 (vergers, their
 * characteristics, resources), CE06/CE08 (progress verger by verger, journal);
 * RC13 for the responsable collecte.
 */
public record SuiviTourneeReponse(
        String tourneeId, LocalDate datePrevue, StatutTournee statutTournee,
        Double quantiteEstimee, Double quantiteTotale,
        LocalDateTime dateDemarrage, LocalDateTime dateCloture,
        int collectesTerminees, int collectesNonRealisees, int collectesTotal,
        List<Collecte> collectes, List<RessourceAffectee> ressources, List<Point> journal) {

    public record Collecte(
            String demandeId, StatutCollecte statut, Double quantiteRecoltee,
            LocalDateTime dateDebut, LocalDateTime dateFin, String commentaire,
            TypeRecolte typeRecolte, LocalDate dateSouhaitee, Double quantiteEstimee, String commentaireDemande,
            String vergerId, String vergerNom, StatutVerger statutVerger, Double superficie, Double rendementEstime,
            Double longitude, Double latitude,
            String agriculteurNom, String agriculteurTelephone, String agriculteurAdresse,
            Double indiceMaturite, LocalDateTime dateMesureMaturite) {
    }

    public record RessourceAffectee(String affectationId, String ressourceId, String libelle, String type,
                                    LocalDate dateAffectation, Double quantite, StatutAffectation statutAffectation) {
    }

    public record Point(LocalDateTime date, String message, boolean automatique) {
    }

    public static SuiviTourneeReponse depuis(SuiviTourneeService.Suivi suivi) {
        Tournee t = suivi.tournee();
        List<Collecte> collectes = suivi.collectes().stream().map(SuiviTourneeReponse::collecte).toList();
        int terminees = (int) collectes.stream().filter(c -> c.statut() == StatutCollecte.TERMINEE).count();
        int nonRealisees = (int) collectes.stream().filter(c -> c.statut() == StatutCollecte.NON_REALISEE).count();
        Double estimee = t.getQuantiteEstimee() != null ? t.getQuantiteEstimee() : t.getQuantiteTotale();
        List<Point> journal = t.getJournal() == null ? List.of()
                : t.getJournal().stream().map(SuiviTourneeReponse::point).toList();
        return new SuiviTourneeReponse(t.getId(), t.getDatePrevue(), t.getStatutTournee(), estimee, t.getQuantiteTotale(),
                t.getDateDemarrage(), t.getDateCloture(), terminees, nonRealisees, collectes.size(), collectes,
                suivi.ressources().stream().map(SuiviTourneeReponse::ressource).toList(), journal);
    }

    private static Collecte collecte(SuiviTourneeService.Collecte c) {
        var s = c.suivi();
        var d = c.demande();
        var v = c.verger();
        Utilisateur a = c.agriculteur();
        String nomAgriculteur = a != null ? (a.getPrenom() + " " + a.getNom()).trim() : null;
        String adresse = a instanceof Agriculteur agri ? agri.getAdresse() : null;
        return new Collecte(s.getDemandeId(), s.getStatut(), s.getQuantiteRecoltee(), s.getDateDebut(), s.getDateFin(),
                s.getCommentaire(),
                d != null ? d.getTypeRecolte() : null, d != null ? d.getDateSouhaitee() : null,
                d != null ? d.getQuantiteEstimee() : null, d != null ? d.getCommentaire() : null,
                v != null ? v.getId() : (d != null ? d.getVergerId() : null), v != null ? v.getNom() : null,
                v != null ? v.getStatutVerger() : null, v != null ? v.getSuperficie() : null,
                v != null ? v.getRendementEstime() : null,
                v != null && v.getLocalisation() != null ? v.getLocalisation().getX() : null,
                v != null && v.getLocalisation() != null ? v.getLocalisation().getY() : null,
                nomAgriculteur, a != null ? a.getTelephone() : null, adresse,
                c.maturite() != null ? c.maturite().getIndiceMaturite() : null,
                c.maturite() != null ? c.maturite().getDateMesure() : null);
    }

    static RessourceAffectee ressource(SuiviTourneeService.RessourceAffectee r) {
        var a = r.affectation();
        return new RessourceAffectee(a.getIdAffectation(), a.getRessourceId(), libelle(r.ressource(), a.getRessourceId()),
                type(r.ressource()), a.getDateAffectation(), a.getQuantite(), a.getStatutAffectation());
    }

    /** "Benne BN-001 (3000 kg)", "Tracteur TR-001 (123 TN 4567)", "Ouvrier Ali Ben Salah". */
    static String libelle(Ressource r, String idParDefaut) {
        if (r == null) {
            return "Ressource " + idParDefaut;
        }
        if (r instanceof Ouvrier o) {
            String nom = ((o.getPrenom() != null ? o.getPrenom() : "") + " " + (o.getNom() != null ? o.getNom() : "")).trim();
            return "Ouvrier " + (nom.isEmpty() ? r.getReference() : nom);
        }
        if (r instanceof Benne b) {
            return "Benne " + r.getReference() + (b.getCapacite() != null ? " (" + Math.round(b.getCapacite()) + " kg)" : "");
        }
        if (r instanceof Tracteur tr) {
            return "Tracteur " + r.getReference() + (tr.getImmatriculation() != null ? " (" + tr.getImmatriculation() + ")" : "");
        }
        String type = r instanceof Equipement e && e.getType() != null && !e.getType().isBlank() ? e.getType() : "Équipement";
        return type + " " + r.getReference();
    }

    private static String type(Ressource r) {
        if (r instanceof Ouvrier) return "OUVRIER";
        if (r instanceof Benne) return "BENNE";
        if (r instanceof Tracteur) return "TRACTEUR";
        return r != null ? "EQUIPEMENT" : null;
    }

    private static Point point(PointAvancement p) {
        return new Point(p.getDate(), p.getMessage(), p.isAutomatique());
    }
}
