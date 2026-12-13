package com.oliveconnect.service.planification;

import com.oliveconnect.entity.enums.StatutMateriel;
import com.oliveconnect.entity.enums.StatutRessource;
import com.oliveconnect.entity.enums.TypeMateriel;
import com.oliveconnect.entity.enums.TypeRessource;
import com.oliveconnect.entity.planification.Benne;
import com.oliveconnect.entity.planification.Equipement;
import com.oliveconnect.entity.planification.Ouvrier;
import com.oliveconnect.entity.planification.Ressource;
import com.oliveconnect.entity.planification.RessourceMaterielle;
import com.oliveconnect.entity.planification.Tracteur;
import com.oliveconnect.exception.RequeteInvalideException;
import com.oliveconnect.exception.RessourceIntrouvableException;
import com.oliveconnect.repository.planification.BenneRepository;
import com.oliveconnect.repository.planification.EquipementRepository;
import com.oliveconnect.repository.planification.OuvrierRepository;
import com.oliveconnect.repository.planification.RessourceRepository;
import com.oliveconnect.repository.planification.TracteurRepository;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * One service for every resource type, same pattern as CompteService in
 * step 12: a shared base (RessourceRepository) for cross-cutting queries,
 * one creerXxx(...) per concrete type.
 *
 * Ressource.statutRessource and Ouvrier.disponibilite are deliberately
 * different signals, not redundant, despite both looking like "is this
 * available": statutRessource is the instantaneous "committed to an
 * affectation right now" state, flipped only by AffectationService when it
 * actually reserves/frees a resource. disponibilite is the worker's own
 * broader availability toggle (RL11 -- e.g. on leave this week), independent
 * of any specific affectation.
 *
 * Tracteur.immatriculation relies on its unique index (step 9) to reject a
 * duplicate plate, rather than a pre-check here like CompteService does for
 * email -- a deliberate simplification given the lower stakes (an ugly
 * DuplicateKeyException here, vs. a confusing account-creation failure
 * there), not an inconsistency I didn't notice.
 */
@Service
public class RessourceService {

    private final RessourceRepository ressourceRepository;
    private final OuvrierRepository ouvrierRepository;
    private final TracteurRepository tracteurRepository;
    private final BenneRepository benneRepository;
    private final EquipementRepository equipementRepository;

    public RessourceService(RessourceRepository ressourceRepository, OuvrierRepository ouvrierRepository,
                             TracteurRepository tracteurRepository, BenneRepository benneRepository,
                             EquipementRepository equipementRepository) {
        this.ressourceRepository = ressourceRepository;
        this.ouvrierRepository = ouvrierRepository;
        this.tracteurRepository = tracteurRepository;
        this.benneRepository = benneRepository;
        this.equipementRepository = equipementRepository;
    }

    public Ouvrier creerOuvrier(String reference, String nom, String prenom, String role) {
        Ouvrier ouvrier = new Ouvrier();
        ouvrier.setReference(reference);
        ouvrier.setTypeRessource(TypeRessource.OUVRIER);
        ouvrier.setStatutRessource(StatutRessource.DISPONIBLE);
        ouvrier.setNom(nom);
        ouvrier.setPrenom(prenom);
        ouvrier.setRole(role);
        ouvrier.setDisponibilite(true);
        return ouvrierRepository.save(ouvrier);
    }

    public Tracteur creerTracteur(String reference, String immatriculation) {
        Tracteur tracteur = new Tracteur();
        remplirMateriel(tracteur, reference, TypeMateriel.TRACTEUR);
        tracteur.setImmatriculation(immatriculation);
        return tracteurRepository.save(tracteur);
    }

    public Benne creerBenne(String reference, Double capacite) {
        Benne benne = new Benne();
        remplirMateriel(benne, reference, TypeMateriel.BENNE);
        benne.setCapacite(capacite);
        return benneRepository.save(benne);
    }

    public Equipement creerEquipement(String reference, String type) {
        Equipement equipement = new Equipement();
        remplirMateriel(equipement, reference, TypeMateriel.EQUIPEMENT);
        equipement.setType(type);
        return equipementRepository.save(equipement);
    }

    /** RC11/RL07 "Consulter la disponibilité des ressources" -- cross-cutting, ouvriers and matériel alike. */
    public List<Ressource> listerDisponibles() {
        return ressourceRepository.findByStatutRessource(StatutRessource.DISPONIBLE);
    }

    public List<Ressource> listerParType(TypeRessource typeRessource) {
        return ressourceRepository.findByTypeRessource(typeRessource);
    }

    /** RC12: finding a benne big enough for the tournee's estimated quantity. */
    public List<Benne> trouverBennesSuffisantes(Double quantiteMinimale) {
        return benneRepository.findByCapaciteGreaterThanEqual(quantiteMinimale);
    }

    public List<Ouvrier> listerOuvriersDisponibles() {
        return ouvrierRepository.findByDisponibilite(true);
    }

    public Ressource trouver(String id) {
        return ressourceRepository.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Ressource introuvable: " + id));
    }

    public List<Ressource> listerToutes() {
        return ressourceRepository.findAll();
    }

    /**
     * RL02-RL05 "Gérer ...": edits a resource. Null fields are left as they
     * are; fields that don't apply to the resource's type are ignored.
     */
    public Ressource modifier(String id, ModificationRessource m) {
        Ressource ressource = trouver(id);
        if (m.reference() != null) {
            exigerNonVide(m.reference(), "La référence");
            ressource.setReference(m.reference().strip());
        }
        if (m.description() != null) {
            ressource.setDescription(m.description().isBlank() ? null : m.description().strip());
        }
        if (ressource instanceof Ouvrier o) {
            if (m.nom() != null) { exigerNonVide(m.nom(), "Le nom"); o.setNom(m.nom().strip()); }
            if (m.prenom() != null) { exigerNonVide(m.prenom(), "Le prénom"); o.setPrenom(m.prenom().strip()); }
            if (m.role() != null) { o.setRole(m.role().strip()); }
        } else if (ressource instanceof Tracteur t && m.immatriculation() != null) {
            exigerNonVide(m.immatriculation(), "L'immatriculation");
            t.setImmatriculation(m.immatriculation().strip());
        } else if (ressource instanceof Benne b && m.capacite() != null) {
            if (m.capacite() <= 0) {
                throw new RequeteInvalideException("La capacité d'une benne doit être positive.");
            }
            b.setCapacite(m.capacite());
        } else if (ressource instanceof Equipement e && m.type() != null) {
            exigerNonVide(m.type(), "Le type d'équipement");
            e.setType(m.type().strip());
        }
        return ressourceRepository.save(ressource);
    }

    public record ModificationRessource(String reference, String description, String nom, String prenom, String role,
                                        String immatriculation, Double capacite, String type) {
    }

    /** RL11: an ouvrier off work, or matériel in maintenance/broken down; see AffectationService.changerDisponibilite. */
    public static boolean estHorsService(Ressource ressource) {
        if (ressource instanceof Ouvrier o) {
            return Boolean.FALSE.equals(o.getDisponibilite());
        }
        return ressource.getStatutRessource() == StatutRessource.EN_MAINTENANCE;
    }

    /**
     * Package-private, for AffectationService: puts a resource out of service
     * (or back) with its reason. Ouvriers use disponibilite, matériel the
     * EN_MAINTENANCE status. The caller then calls actualiserStatut.
     */
    void changerEtatService(Ressource ressource, boolean enService, String motif) {
        if (ressource instanceof Ouvrier o) {
            o.setDisponibilite(enService);
        } else {
            ressource.setStatutRessource(enService ? StatutRessource.DISPONIBLE : StatutRessource.EN_MAINTENANCE);
        }
        ressource.setMotifIndisponibilite(enService ? null : motif);
    }

    /**
     * Package-private, for AffectationService: statutRessource follows the
     * resource's commitments -- RESERVEE while it has an affectation still to
     * honour (on any date), DISPONIBLE otherwise -- except that EN_MAINTENANCE
     * stays until the logistique puts it back in service. statutMateriel mirrors it.
     */
    Ressource actualiserStatut(Ressource ressource, boolean engagee) {
        if (ressource.getStatutRessource() != StatutRessource.EN_MAINTENANCE) {
            ressource.setStatutRessource(engagee ? StatutRessource.RESERVEE : StatutRessource.DISPONIBLE);
        }
        if (ressource instanceof RessourceMaterielle m) {
            m.setStatutMateriel(ressource.getStatutRessource() == StatutRessource.EN_MAINTENANCE ? StatutMateriel.EN_MAINTENANCE
                    : engagee ? StatutMateriel.AFFECTE : StatutMateriel.DISPONIBLE);
        }
        return ressourceRepository.save(ressource);
    }

    private static void exigerNonVide(String valeur, String champ) {
        if (valeur.isBlank()) {
            throw new RequeteInvalideException(champ + " ne peut pas être vide.");
        }
    }

    private void remplirMateriel(RessourceMaterielle materiel, String reference, TypeMateriel typeMateriel) {
        materiel.setReference(reference);
        materiel.setTypeRessource(TypeRessource.MATERIEL);
        materiel.setStatutRessource(StatutRessource.DISPONIBLE);
        materiel.setTypeMateriel(typeMateriel);
        materiel.setStatutMateriel(StatutMateriel.DISPONIBLE);
    }
}
