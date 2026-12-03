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

    /** RL11 "Mettre à jour les disponibilités" -- see the class-level note on why this isn't statutRessource. */
    public Ouvrier mettreAJourDisponibiliteOuvrier(String id, boolean disponible) {
        Ouvrier ouvrier = ouvrierRepository.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Ouvrier introuvable: " + id));
        ouvrier.setDisponibilite(disponible);
        return ouvrierRepository.save(ouvrier);
    }

    /** Package-private: called by AffectationService (same domain) when a resource is reserved for, or freed from, a tournee. */
    Ressource changerStatutRessource(String id, StatutRessource nouveauStatut) {
        Ressource ressource = ressourceRepository.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Ressource introuvable: " + id));
        ressource.setStatutRessource(nouveauStatut);
        return ressourceRepository.save(ressource);
    }

    private void remplirMateriel(RessourceMaterielle materiel, String reference, TypeMateriel typeMateriel) {
        materiel.setReference(reference);
        materiel.setTypeRessource(TypeRessource.MATERIEL);
        materiel.setStatutRessource(StatutRessource.DISPONIBLE);
        materiel.setTypeMateriel(typeMateriel);
        materiel.setStatutMateriel(StatutMateriel.DISPONIBLE);
    }
}
