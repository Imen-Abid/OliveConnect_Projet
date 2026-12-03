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
import com.oliveconnect.repository.utilisateurs.AdministrateurRepository;
import com.oliveconnect.repository.utilisateurs.AgriculteurRepository;
import com.oliveconnect.repository.utilisateurs.ChefEquipeRepository;
import com.oliveconnect.repository.utilisateurs.ResponsableCollecteRepository;
import com.oliveconnect.repository.utilisateurs.ResponsableLogistiqueRepository;
import com.oliveconnect.repository.utilisateurs.ResponsablePressoirRepository;
import com.oliveconnect.repository.utilisateurs.UtilisateurRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/**
 * Creates accounts of any of the six profiles -- backs AD02 "Gérer les
 * comptes utilisateurs" (an Administrateur provisioning staff accounts
 * directly) and is also what DemandeInscriptionService calls into when a
 * registration request is accepted, so account-creation logic (uniqueness
 * check, role lookup, common fields) lives in exactly one place instead of
 * being duplicated between the two flows.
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

    public CompteService(UtilisateurRepository utilisateurRepository,
                          AgriculteurRepository agriculteurRepository,
                          ChefEquipeRepository chefEquipeRepository,
                          ResponsableCollecteRepository responsableCollecteRepository,
                          ResponsableLogistiqueRepository responsableLogistiqueRepository,
                          ResponsablePressoirRepository responsablePressoirRepository,
                          AdministrateurRepository administrateurRepository,
                          RoleService roleService,
                          PasswordEncoder passwordEncoder) {
        this.utilisateurRepository = utilisateurRepository;
        this.agriculteurRepository = agriculteurRepository;
        this.chefEquipeRepository = chefEquipeRepository;
        this.responsableCollecteRepository = responsableCollecteRepository;
        this.responsableLogistiqueRepository = responsableLogistiqueRepository;
        this.responsablePressoirRepository = responsablePressoirRepository;
        this.administrateurRepository = administrateurRepository;
        this.roleService = roleService;
        this.passwordEncoder = passwordEncoder;
    }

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
