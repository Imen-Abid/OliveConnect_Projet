package com.oliveconnect.controller.utilisateurs;

import com.oliveconnect.entity.utilisateurs.Administrateur;
import com.oliveconnect.entity.utilisateurs.Agriculteur;
import com.oliveconnect.entity.utilisateurs.ChefEquipe;
import com.oliveconnect.entity.utilisateurs.ResponsableCollecte;
import com.oliveconnect.entity.utilisateurs.ResponsableLogistique;
import com.oliveconnect.entity.utilisateurs.ResponsablePressoir;
import com.oliveconnect.service.utilisateurs.CompteService;
import com.oliveconnect.service.utilisateurs.RoleService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import com.oliveconnect.entity.utilisateurs.Utilisateur;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * AD02 "gérer les comptes utilisateurs": an Administrateur provisioning
 * staff/member accounts directly. Every endpoint here is admin-only (unlike
 * InscriptionController's public soumettre()) -- a class-level
 * @PreAuthorize covers all six, since there's no mixed-access endpoint in
 * this controller.
 *
 * Every account created here is INACTIVE with no password: the person gets
 * an email with an invitation link and chooses their own password there
 * (POST /api/auth/activer-compte). That also proves they own the email.
 */
@RestController
@RequestMapping("/api/comptes")
@PreAuthorize("hasRole('ADMINISTRATEUR')")
public class CompteController {

    private final CompteService compteService;
    private final RoleService roleService;

    public CompteController(CompteService compteService, RoleService roleService) {
        this.compteService = compteService;
        this.roleService = roleService;
    }

    @PostMapping("/agriculteurs")
    @ResponseStatus(HttpStatus.CREATED)
    public CompteReponse creerAgriculteur(@Valid @RequestBody CreationAgriculteurRequest requete) {
        Agriculteur agriculteur = compteService.inviterAgriculteur(requete.nom(), requete.prenom(), requete.email(),
                requete.telephone(), requete.numeroAdherent(), requete.adresse());
        return CompteReponse.depuis(agriculteur, "AGRICULTEUR");
    }

    @PostMapping("/chefs-equipe")
    @ResponseStatus(HttpStatus.CREATED)
    public CompteReponse creerChefEquipe(@Valid @RequestBody CreationChefEquipeRequest requete) {
        ChefEquipe chefEquipe = compteService.inviterChefEquipe(requete.nom(), requete.prenom(), requete.email(),
                requete.telephone(), requete.matricule());
        return CompteReponse.depuis(chefEquipe, "CHEF_EQUIPE");
    }

    @PostMapping("/responsables-collecte")
    @ResponseStatus(HttpStatus.CREATED)
    public CompteReponse creerResponsableCollecte(@Valid @RequestBody CreationCompteRequest requete) {
        ResponsableCollecte responsable = compteService.inviterResponsableCollecte(requete.nom(), requete.prenom(),
                requete.email(), requete.telephone());
        return CompteReponse.depuis(responsable, "RESPONSABLE_COLLECTE");
    }

    @PostMapping("/responsables-logistique")
    @ResponseStatus(HttpStatus.CREATED)
    public CompteReponse creerResponsableLogistique(@Valid @RequestBody CreationCompteRequest requete) {
        ResponsableLogistique responsable = compteService.inviterResponsableLogistique(requete.nom(), requete.prenom(),
                requete.email(), requete.telephone());
        return CompteReponse.depuis(responsable, "RESPONSABLE_LOGISTIQUE");
    }

    @PostMapping("/responsables-pressoir")
    @ResponseStatus(HttpStatus.CREATED)
    public CompteReponse creerResponsablePressoir(@Valid @RequestBody CreationCompteRequest requete) {
        ResponsablePressoir responsable = compteService.inviterResponsablePressoir(requete.nom(), requete.prenom(),
                requete.email(), requete.telephone());
        return CompteReponse.depuis(responsable, "RESPONSABLE_PRESSOIR");
    }

    @PostMapping("/administrateurs")
    @ResponseStatus(HttpStatus.CREATED)
    public CompteReponse creerAdministrateur(@Valid @RequestBody CreationCompteRequest requete) {
        Administrateur administrateur = compteService.inviterAdministrateur(requete.nom(), requete.prenom(),
                requete.email(), requete.telephone());
        return CompteReponse.depuis(administrateur, "ADMINISTRATEUR");
    }

    /** The invitation link expired or got lost: emails a new one (the old one stops working). */
    @PostMapping("/{id}/renvoyer-invitation")
    public CompteReponse renvoyerInvitation(@PathVariable String id) {
        Utilisateur utilisateur = compteService.renvoyerInvitation(id);
        return CompteReponse.depuis(utilisateur, roleService.nomDuRole(utilisateur.getRoleId()));
    }
}
