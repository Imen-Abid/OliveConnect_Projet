package com.oliveconnect.controller.planification;

import com.oliveconnect.entity.enums.TypeRessource;
import com.oliveconnect.entity.planification.Ouvrier;
import com.oliveconnect.service.planification.AffectationService;
import com.oliveconnect.service.planification.RessourceService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * RL07/RL08-RL11 (ResponsableLogistique provisioning and tracking
 * ouvriers/matériel) + RC11/RC12 (ResponsableCollecte's read-only need to
 * check availability and find a big-enough benne before planning a tournée)
 * -- creation stays RESPONSABLE_LOGISTIQUE-only, the two "disponibilité"
 * read endpoints are shared by both roles.
 */
@RestController
@RequestMapping("/api/ressources")
public class RessourceController {

    private final RessourceService ressourceService;
    private final AffectationService affectationService;

    public RessourceController(RessourceService ressourceService, AffectationService affectationService) {
        this.ressourceService = ressourceService;
        this.affectationService = affectationService;
    }

    /** RL07 "Consulter la disponibilité des ressources" at a date (default: today). */
    @GetMapping("/disponibilite")
    @PreAuthorize("hasAnyRole('RESPONSABLE_LOGISTIQUE', 'RESPONSABLE_COLLECTE')")
    public List<DisponibiliteRessourceReponse> disponibiliteAu(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        LocalDate jour = date != null ? date : LocalDate.now();
        return affectationService.disponibilitesAu(jour).stream().map(d -> DisponibiliteRessourceReponse.depuis(d, jour)).toList();
    }

    /** RL02-RL05: edit an ouvrier, tracteur, benne or équipement. */
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('RESPONSABLE_LOGISTIQUE')")
    public RessourceReponse modifier(@PathVariable String id, @Valid @RequestBody ModifierRessourceRequest r) {
        return RessourceReponse.depuis(ressourceService.modifier(id, new RessourceService.ModificationRessource(
                r.reference(), r.description(), r.nom(), r.prenom(), r.role(), r.immatriculation(), r.capacite(), r.type())));
    }

    /**
     * RL11 for any resource: out of service (ouvrier off work, matériel in
     * maintenance) with a reason, or back. Returns the planned tournées it can
     * no longer serve; their responsables collecte and chefs d'équipe are told.
     */
    @PutMapping("/{id}/disponibilite")
    @PreAuthorize("hasRole('RESPONSABLE_LOGISTIQUE')")
    public Map<String, Object> changerDisponibilite(@PathVariable String id, @Valid @RequestBody MettreAJourDisponibiliteRequest requete) {
        AffectationService.ChangementDisponibilite c = affectationService.changerDisponibilite(id, requete.disponible(), requete.motif());
        return Map.of("ressource", RessourceReponse.depuis(c.ressource()),
                "tourneesImpactees", c.tourneesImpactees().stream().map(UtilisationRessourceReponse::depuis).toList());
    }

    /** RL03 "suivre": the resource's affectations with their tournées, most recent first. */
    @GetMapping("/{id}/historique")
    @PreAuthorize("hasRole('RESPONSABLE_LOGISTIQUE')")
    public List<UtilisationRessourceReponse> historique(@PathVariable String id) {
        return affectationService.historique(id).stream().map(UtilisationRessourceReponse::depuis).toList();
    }

    @PostMapping("/ouvriers")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('RESPONSABLE_LOGISTIQUE')")
    public RessourceReponse creerOuvrier(@Valid @RequestBody CreerOuvrierRequest requete) {
        Ouvrier ouvrier = ressourceService.creerOuvrier(requete.reference(), requete.nom(), requete.prenom(), requete.role());
        return RessourceReponse.depuis(ouvrier);
    }

    @PostMapping("/tracteurs")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('RESPONSABLE_LOGISTIQUE')")
    public RessourceReponse creerTracteur(@Valid @RequestBody CreerTracteurRequest requete) {
        return RessourceReponse.depuis(ressourceService.creerTracteur(requete.reference(), requete.immatriculation()));
    }

    @PostMapping("/bennes")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('RESPONSABLE_LOGISTIQUE')")
    public RessourceReponse creerBenne(@Valid @RequestBody CreerBenneRequest requete) {
        return RessourceReponse.depuis(ressourceService.creerBenne(requete.reference(), requete.capacite()));
    }

    @PostMapping("/equipements")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('RESPONSABLE_LOGISTIQUE')")
    public RessourceReponse creerEquipement(@Valid @RequestBody CreerEquipementRequest requete) {
        return RessourceReponse.depuis(ressourceService.creerEquipement(requete.reference(), requete.type()));
    }

    @GetMapping("/disponibles")
    @PreAuthorize("hasAnyRole('RESPONSABLE_LOGISTIQUE', 'RESPONSABLE_COLLECTE')")
    public List<RessourceReponse> listerDisponibles() {
        return ressourceService.listerDisponibles().stream().map(RessourceReponse::depuis).toList();
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('RESPONSABLE_LOGISTIQUE', 'RESPONSABLE_COLLECTE')")
    public List<RessourceReponse> listerParType(@RequestParam TypeRessource type) {
        return ressourceService.listerParType(type).stream().map(RessourceReponse::depuis).toList();
    }

    @GetMapping("/bennes/suffisantes")
    @PreAuthorize("hasRole('RESPONSABLE_COLLECTE')")
    public List<RessourceReponse> trouverBennesSuffisantes(@RequestParam Double quantiteMinimale) {
        return ressourceService.trouverBennesSuffisantes(quantiteMinimale).stream().map(RessourceReponse::depuis).toList();
    }

    @GetMapping("/ouvriers/disponibles")
    @PreAuthorize("hasRole('RESPONSABLE_LOGISTIQUE')")
    public List<RessourceReponse> listerOuvriersDisponibles() {
        return ressourceService.listerOuvriersDisponibles().stream().map(RessourceReponse::depuis).toList();
    }

    @PutMapping("/ouvriers/{id}/disponibilite")
    @PreAuthorize("hasRole('RESPONSABLE_LOGISTIQUE')")
    public RessourceReponse mettreAJourDisponibilite(@PathVariable String id, @Valid @RequestBody MettreAJourDisponibiliteRequest requete) {
        return RessourceReponse.depuis(affectationService.changerDisponibilite(id, requete.disponible(), requete.motif()).ressource());
    }
}
