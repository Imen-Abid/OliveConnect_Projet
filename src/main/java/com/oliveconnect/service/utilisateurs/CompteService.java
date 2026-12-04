package com.oliveconnect.service.utilisateurs;

import com.oliveconnect.entity.utilisateurs.Administrateur;
import com.oliveconnect.entity.utilisateurs.Agriculteur;
import com.oliveconnect.entity.utilisateurs.ChefEquipe;
import com.oliveconnect.entity.utilisateurs.ResponsableCollecte;
import com.oliveconnect.entity.utilisateurs.ResponsableLogistique;
import com.oliveconnect.entity.utilisateurs.ResponsablePressoir;
import com.oliveconnect.entity.utilisateurs.Role;
import com.oliveconnect.entity.utilisateurs.Utilisateur;
import com.oliveconnect.exception.ConflitMetierException;
import com.oliveconnect.exception.RequeteInvalideException;
import com.oliveconnect.exception.RessourceIntrouvableException;
import com.oliveconnect.repository.utilisateurs.AdministrateurRepository;
import com.oliveconnect.repository.utilisateurs.AgriculteurRepository;
import com.oliveconnect.repository.utilisateurs.ChefEquipeRepository;
import com.oliveconnect.repository.utilisateurs.ResponsableCollecteRepository;
import com.oliveconnect.repository.utilisateurs.ResponsableLogistiqueRepository;
import com.oliveconnect.repository.utilisateurs.ResponsablePressoirRepository;
import com.oliveconnect.repository.utilisateurs.UtilisateurRepository;
import com.oliveconnect.security.JetonsSecurite;
import com.oliveconnect.service.email.EmailService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.function.UnaryOperator;

/**
 * Creates accounts of any of the six profiles -- backs AD02 "Gérer les
 * comptes utilisateurs" (an Administrateur provisioning staff accounts
 * directly) and is also what DemandeInscriptionService calls into when a
 * registration request is accepted, so account-creation logic (uniqueness
 * check, role lookup, common fields) lives in exactly one place instead of
 * being duplicated between the two flows.
 *
 * Two ways to create a staff account:
 * - inviter*(): what CompteController uses. The account is created INACTIVE
 *   with no password, and an invitation link is emailed. The person opens it
 *   and chooses their own password (activerParInvitation), which both proves
 *   they own the email and means the Administrateur never knows anyone's
 *   password.
 * - creer*(): immediate, active account with a password chosen by the
 *   caller. Kept for internal use (tests, seeders) -- no longer exposed over
 *   HTTP.
 */
@Slf4j
@Service
public class CompteService {

    private final UtilisateurRepository utilisateurRepository;
    private final AgriculteurRepository agriculteurRepository;
    private final ChefEquipeRepository chefEquipeRepository;
    private final ResponsableCollecteRepository responsableCollecteRepository;
    private final ResponsableLogistiqueRepository responsableLogistiqueRepository;
    private final ResponsablePressoirRepository responsablePressoirRepository;
    private final AdministrateurRepository administrateurRepository;
    private final RoleService roleService;
    private final PasswordEncoder passwordEncoder;
    private final JetonsSecurite jetonsSecurite;
    private final EmailService emailService;

    static final Duration VALIDITE_INVITATION = Duration.ofHours(72);

    public CompteService(UtilisateurRepository utilisateurRepository,
                          AgriculteurRepository agriculteurRepository,
                          ChefEquipeRepository chefEquipeRepository,
                          ResponsableCollecteRepository responsableCollecteRepository,
                          ResponsableLogistiqueRepository responsableLogistiqueRepository,
                          ResponsablePressoirRepository responsablePressoirRepository,
                          AdministrateurRepository administrateurRepository,
                          RoleService roleService,
                          PasswordEncoder passwordEncoder,
                          JetonsSecurite jetonsSecurite,
                          EmailService emailService) {
        this.utilisateurRepository = utilisateurRepository;
        this.agriculteurRepository = agriculteurRepository;
        this.chefEquipeRepository = chefEquipeRepository;
        this.responsableCollecteRepository = responsableCollecteRepository;
        this.responsableLogistiqueRepository = responsableLogistiqueRepository;
        this.responsablePressoirRepository = responsablePressoirRepository;
        this.administrateurRepository = administrateurRepository;
        this.roleService = roleService;
        this.passwordEncoder = passwordEncoder;
        this.jetonsSecurite = jetonsSecurite;
        this.emailService = emailService;
    }

    // ---------------------------------------------------------------------
    // Invitation flow (AD02 over HTTP): inactive account + emailed link
    // ---------------------------------------------------------------------

    public Agriculteur inviterAgriculteur(String nom, String prenom, String email, String telephone,
                                           String numeroAdherent, String adresse) {
        Agriculteur agriculteur = new Agriculteur();
        remplirChampsCommuns(agriculteur, nom, prenom, email, telephone, null, "AGRICULTEUR");
        agriculteur.setNumeroAdherent(numeroAdherent);
        agriculteur.setAdresse(adresse);
        return inviter(agriculteur, "AGRICULTEUR", agriculteurRepository::save);
    }

    public ChefEquipe inviterChefEquipe(String nom, String prenom, String email, String telephone, String matricule) {
        ChefEquipe chefEquipe = new ChefEquipe();
        remplirChampsCommuns(chefEquipe, nom, prenom, email, telephone, null, "CHEF_EQUIPE");
        chefEquipe.setMatricule(matricule);
        return inviter(chefEquipe, "CHEF_EQUIPE", chefEquipeRepository::save);
    }

    public ResponsableCollecte inviterResponsableCollecte(String nom, String prenom, String email, String telephone) {
        ResponsableCollecte responsable = new ResponsableCollecte();
        remplirChampsCommuns(responsable, nom, prenom, email, telephone, null, "RESPONSABLE_COLLECTE");
        return inviter(responsable, "RESPONSABLE_COLLECTE", responsableCollecteRepository::save);
    }

    public ResponsableLogistique inviterResponsableLogistique(String nom, String prenom, String email, String telephone) {
        ResponsableLogistique responsable = new ResponsableLogistique();
        remplirChampsCommuns(responsable, nom, prenom, email, telephone, null, "RESPONSABLE_LOGISTIQUE");
        return inviter(responsable, "RESPONSABLE_LOGISTIQUE", responsableLogistiqueRepository::save);
    }

    public ResponsablePressoir inviterResponsablePressoir(String nom, String prenom, String email, String telephone) {
        ResponsablePressoir responsable = new ResponsablePressoir();
        remplirChampsCommuns(responsable, nom, prenom, email, telephone, null, "RESPONSABLE_PRESSOIR");
        return inviter(responsable, "RESPONSABLE_PRESSOIR", responsablePressoirRepository::save);
    }

    public Administrateur inviterAdministrateur(String nom, String prenom, String email, String telephone) {
        Administrateur administrateur = new Administrateur();
        remplirChampsCommuns(administrateur, nom, prenom, email, telephone, null, "ADMINISTRATEUR");
        return inviter(administrateur, "ADMINISTRATEUR", administrateurRepository::save);
    }

    /**
     * Administrateur action: emails a new invitation link to an account that
     * hasn't chosen its password yet (e.g. the first link expired or the email
     * got lost). The previous link stops working.
     */
    public Utilisateur renvoyerInvitation(String utilisateurId) {
        Utilisateur utilisateur = utilisateurRepository.findById(utilisateurId)
                .orElseThrow(() -> new RessourceIntrouvableException("Utilisateur introuvable: " + utilisateurId));
        if (utilisateur.getMotDePasse() != null) {
            throw new ConflitMetierException("Ce compte est déjà activé : il n'y a pas d'invitation à renvoyer.");
        }
        return inviter(utilisateur, roleService.nomDuRole(utilisateur.getRoleId()), utilisateurRepository::save);
    }

    /**
     * Public (the person isn't logged in -- they have no password yet): the
     * token from the invitation link + the password they chose. Activates the
     * account and burns the token, so the link works only once.
     */
    public Utilisateur activerParInvitation(String jeton, String motDePasseClair) {
        Utilisateur utilisateur = utilisateurRepository.findByInvitationTokenHash(jetonsSecurite.hacherJeton(jeton))
                .orElseThrow(() -> new RequeteInvalideException(
                        "Lien d'activation invalide ou déjà utilisé. Demandez à l'administrateur de vous renvoyer une invitation."));
        if (utilisateur.getInvitationExpiration() == null || Instant.now().isAfter(utilisateur.getInvitationExpiration())) {
            throw new RequeteInvalideException(
                    "Ce lien d'activation a expiré. Demandez à l'administrateur de vous renvoyer une invitation.");
        }
        utilisateur.setMotDePasse(passwordEncoder.encode(motDePasseClair));
        utilisateur.setActif(true);
        utilisateur.setInvitationTokenHash(null);
        utilisateur.setInvitationExpiration(null);
        Utilisateur sauvegarde = utilisateurRepository.save(utilisateur);
        log.info("Compte {} activé par invitation", sauvegarde.getEmail());
        return sauvegarde;
    }

    /** Inactive + no password + fresh token hash, saved, then the link is emailed (with the clear token). */
    private <T extends Utilisateur> T inviter(T utilisateur, String roleNom, UnaryOperator<T> sauvegarde) {
        String jeton = jetonsSecurite.genererJeton();
        utilisateur.setActif(false);
        utilisateur.setMotDePasse(null);
        utilisateur.setInvitationTokenHash(jetonsSecurite.hacherJeton(jeton));
        utilisateur.setInvitationExpiration(Instant.now().plus(VALIDITE_INVITATION));
        T enregistre = sauvegarde.apply(utilisateur);
        emailService.envoyerInvitation(enregistre.getEmail(), enregistre.getPrenom(), roleNom, jeton,
                VALIDITE_INVITATION.toHours());
        log.info("Invitation envoyée à {} ({})", enregistre.getEmail(), roleNom);
        return enregistre;
    }

    // ---------------------------------------------------------------------
    // Direct creation with a known password (internal use: tests, seeders)
    // ---------------------------------------------------------------------

    public Agriculteur creerAgriculteur(String nom, String prenom, String email, String telephone,
                                         String motDePasseClair, String numeroAdherent, String adresse) {
        return creerAgriculteurAvecMotDePasseHache(nom, prenom, email, telephone,
                passwordEncoder.encode(motDePasseClair), numeroAdherent, adresse);
    }

    /**
     * Package-private: used only by DemandeInscriptionService#accepter, whose
     * DemandeInscription.motDePasse is already hashed (hashed at soumettre()
     * time, never stored in clear -- see that class). Re-hashing it here
     * would hash a hash, and the account would never be able to log back in
     * with its original password.
     */
    Agriculteur creerAgriculteurAvecMotDePasseHache(String nom, String prenom, String email, String telephone,
                                                     String motDePasseHache, String numeroAdherent, String adresse) {
        Agriculteur agriculteur = new Agriculteur();
        remplirChampsCommuns(agriculteur, nom, prenom, email, telephone, motDePasseHache, "AGRICULTEUR");
        agriculteur.setNumeroAdherent(numeroAdherent);
        agriculteur.setAdresse(adresse);
        return agriculteurRepository.save(agriculteur);
    }

    public ChefEquipe creerChefEquipe(String nom, String prenom, String email, String telephone,
                                       String motDePasseClair, String matricule) {
        ChefEquipe chefEquipe = new ChefEquipe();
        remplirChampsCommuns(chefEquipe, nom, prenom, email, telephone, passwordEncoder.encode(motDePasseClair), "CHEF_EQUIPE");
        chefEquipe.setMatricule(matricule);
        return chefEquipeRepository.save(chefEquipe);
    }

    public ResponsableCollecte creerResponsableCollecte(String nom, String prenom, String email,
                                                         String telephone, String motDePasseClair) {
        ResponsableCollecte responsable = new ResponsableCollecte();
        remplirChampsCommuns(responsable, nom, prenom, email, telephone, passwordEncoder.encode(motDePasseClair), "RESPONSABLE_COLLECTE");
        return responsableCollecteRepository.save(responsable);
    }

    public ResponsableLogistique creerResponsableLogistique(String nom, String prenom, String email,
                                                             String telephone, String motDePasseClair) {
        ResponsableLogistique responsable = new ResponsableLogistique();
        remplirChampsCommuns(responsable, nom, prenom, email, telephone, passwordEncoder.encode(motDePasseClair), "RESPONSABLE_LOGISTIQUE");
        return responsableLogistiqueRepository.save(responsable);
    }

    public ResponsablePressoir creerResponsablePressoir(String nom, String prenom, String email,
                                                         String telephone, String motDePasseClair) {
        ResponsablePressoir responsable = new ResponsablePressoir();
        remplirChampsCommuns(responsable, nom, prenom, email, telephone, passwordEncoder.encode(motDePasseClair), "RESPONSABLE_PRESSOIR");
        return responsablePressoirRepository.save(responsable);
    }

    public Administrateur creerAdministrateur(String nom, String prenom, String email,
                                               String telephone, String motDePasseClair) {
        Administrateur administrateur = new Administrateur();
        remplirChampsCommuns(administrateur, nom, prenom, email, telephone, passwordEncoder.encode(motDePasseClair), "ADMINISTRATEUR");
        return administrateurRepository.save(administrateur);
    }

    /** Shared by every creer* method above: never hashes (callers decide), always checks email uniqueness and resolves the role. */
    private void remplirChampsCommuns(Utilisateur utilisateur, String nom, String prenom, String email,
                                       String telephone, String motDePasseHache, String roleNom) {
        email = Emails.normaliser(email);
        if (utilisateurRepository.existsByEmail(email)) {
            throw new ConflitMetierException("Un compte existe déjà avec cet email: " + email);
        }
        Role role = roleService.trouverParNom(roleNom)
                .orElseThrow(() -> new ConflitMetierException("Rôle inconnu: " + roleNom));
        utilisateur.setNom(nom);
        utilisateur.setPrenom(prenom);
        utilisateur.setEmail(email);
        utilisateur.setTelephone(telephone);
        utilisateur.setMotDePasse(motDePasseHache);
        utilisateur.setActif(true);
        utilisateur.setDateCreation(LocalDateTime.now());
        utilisateur.setRoleId(role.getId());
        log.info("Nouveau compte créé : email={}, role={}", email, roleNom);
    }
}
