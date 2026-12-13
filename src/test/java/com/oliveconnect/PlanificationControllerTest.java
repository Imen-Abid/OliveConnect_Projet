package com.oliveconnect;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.oliveconnect.entity.enums.TypeRecolte;
import com.oliveconnect.entity.vergers.DemandeRecolte;
import com.oliveconnect.entity.vergers.Verger;
import com.oliveconnect.service.utilisateurs.CompteService;
import com.oliveconnect.service.vergers.DemandeRecolteService;
import com.oliveconnect.service.vergers.VergerService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Permanent HTTP-level coverage for step 20's four new controllers
 * (TourneeController, RessourceController, AffectationController,
 * IncidentController). Verger/demande fixtures are created directly via
 * VergerService/DemandeRecolteService rather than through
 * VergersControllerTest's own endpoints -- those are already covered there;
 * here they're just setup for the planification endpoints actually under test.
 */
@SpringBootTest
@AutoConfigureMockMvc
class PlanificationControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private CompteService compteService;
    @Autowired private VergerService vergerService;
    @Autowired private DemandeRecolteService demandeRecolteService;
    @Autowired private ObjectMapper objectMapper;

    @Test
    void planifierIsResponsableCollecteOnlyAndAssignsTheGivenChefEquipe() throws Exception {
        String demandeId = creerDemandeValidee();
        Compte chef = creerCompteEtConnecter("CHEF_EQUIPE", "Chef", "Planif");
        Compte rc = creerCompteEtConnecter("RESPONSABLE_COLLECTE", "RC", "Planif");
        Compte agri = creerCompteEtConnecter("AGRICULTEUR", "Agri", "Planif");

        Map<String, Object> requete = Map.of("chefEquipeId", chef.id(), "datePrevue", "2026-12-20", "demandeIds", java.util.List.of(demandeId));

        mockMvc.perform(post("/api/tournees").header("Authorization", "Bearer " + agri.token())
                        .contentType("application/json").content(objectMapper.writeValueAsString(requete)))
                .andExpect(status().isForbidden());

        String corpsJson = mockMvc.perform(post("/api/tournees").header("Authorization", "Bearer " + rc.token())
                        .contentType("application/json").content(objectMapper.writeValueAsString(requete)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.chefEquipeId").value(chef.id()))
                .andExpect(jsonPath("$.statutTournee").value("PLANIFIEE"))
                .andReturn().getResponse().getContentAsString();
        String tourneeId = (String) objectMapper.readValue(corpsJson, Map.class).get("id");

        mockMvc.perform(get("/api/tournees/moi").header("Authorization", "Bearer " + chef.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + tourneeId + "')]").exists());

        mockMvc.perform(get("/api/tournees").param("statut", "PLANIFIEE").header("Authorization", "Bearer " + chef.token()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/tournees").param("statut", "PLANIFIEE").header("Authorization", "Bearer " + rc.token()))
                .andExpect(status().isOk());
    }

    @Test
    void tourneeLifecycleEnforcesChefEquipeOwnership() throws Exception {
        String demandeId = creerDemandeValidee();
        Compte chefProprietaire = creerCompteEtConnecter("CHEF_EQUIPE", "Chef", "Owner");
        Compte autreChef = creerCompteEtConnecter("CHEF_EQUIPE", "Chef", "Autre");
        Compte rc = creerCompteEtConnecter("RESPONSABLE_COLLECTE", "RC", "Lifecycle");

        String tourneeId = planifier(rc.token(), chefProprietaire.id(), demandeId);

        mockMvc.perform(post("/api/tournees/" + tourneeId + "/demarrer").header("Authorization", "Bearer " + autreChef.token()))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/tournees/" + tourneeId + "/demarrer").header("Authorization", "Bearer " + chefProprietaire.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statutTournee").value("EN_COURS"));

        mockMvc.perform(put("/api/tournees/" + tourneeId + "/quantite").header("Authorization", "Bearer " + chefProprietaire.token())
                        .contentType("application/json").content(objectMapper.writeValueAsString(Map.of("quantiteReelle", 450.0))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantiteTotale").value(450.0));

        mockMvc.perform(post("/api/tournees/" + tourneeId + "/cloturer").header("Authorization", "Bearer " + chefProprietaire.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statutTournee").value("TERMINEE"));
    }

    @Test
    void severalResourcesWithoutAPlateCanCoexistButTwoTractorsCannotShareOne() throws Exception {
        Compte logistique = creerCompteEtConnecter("RESPONSABLE_LOGISTIQUE", "RL", "Index");

        // Bennes/ouvriers have no immatriculation: they must not collide with each other.
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/api/ressources/ouvriers").header("Authorization", "Bearer " + logistique.token())
                            .contentType("application/json")
                            .content(objectMapper.writeValueAsString(Map.of("reference", "OUV-IDX-" + i, "nom", "Ben", "prenom", "Ali" + i, "role", "RECOLTEUR"))))
                    .andExpect(status().isCreated());
        }

        String plaque = "999TN" + System.nanoTime();
        mockMvc.perform(post("/api/ressources/tracteurs").header("Authorization", "Bearer " + logistique.token())
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("reference", "TR-IDX-1", "immatriculation", plaque))))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/ressources/tracteurs").header("Authorization", "Bearer " + logistique.token())
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("reference", "TR-IDX-2", "immatriculation", plaque))))
                .andExpect(status().isConflict());
    }

    @Test
    void ressourceCreationIsResponsableLogistiqueOnlyButDisponibilitesAreSharedWithResponsableCollecte() throws Exception {
        Compte logistique = creerCompteEtConnecter("RESPONSABLE_LOGISTIQUE", "RL", "Ressource");
        Compte rc = creerCompteEtConnecter("RESPONSABLE_COLLECTE", "RC", "Ressource");
        Compte agri = creerCompteEtConnecter("AGRICULTEUR", "Agri", "Ressource");

        mockMvc.perform(post("/api/ressources/tracteurs").header("Authorization", "Bearer " + rc.token())
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("reference", "TR-X", "immatriculation", "123TN" + System.nanoTime()))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/ressources/tracteurs").header("Authorization", "Bearer " + logistique.token())
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("reference", "TR-Y", "immatriculation", "456TN" + System.nanoTime()))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statutRessource").value("DISPONIBLE"));

        mockMvc.perform(get("/api/ressources/disponibles").header("Authorization", "Bearer " + agri.token()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/ressources/disponibles").header("Authorization", "Bearer " + rc.token()))
                .andExpect(status().isOk());

        String corpsJson = mockMvc.perform(post("/api/ressources/ouvriers").header("Authorization", "Bearer " + logistique.token())
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("reference", "OUV-X", "nom", "Ben", "prenom", "Ali", "role", "RECOLTEUR"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String ouvrierId = (String) objectMapper.readValue(corpsJson, Map.class).get("id");

        mockMvc.perform(put("/api/ressources/ouvriers/" + ouvrierId + "/disponibilite").header("Authorization", "Bearer " + logistique.token())
                        .contentType("application/json").content(objectMapper.writeValueAsString(Map.of("disponible", false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.disponibilite").value(false));
    }

    @Test
    void affectationRejectsDoubleBookingAndFreeingMakesTheResourceAvailableAgain() throws Exception {
        String demandeId = creerDemandeValidee();
        Compte chef = creerCompteEtConnecter("CHEF_EQUIPE", "Chef", "Affect");
        Compte rc = creerCompteEtConnecter("RESPONSABLE_COLLECTE", "RC", "Affect");
        Compte logistique = creerCompteEtConnecter("RESPONSABLE_LOGISTIQUE", "RL", "Affect");
        String tourneeId = planifier(rc.token(), chef.id(), demandeId);

        String tracteurJson = mockMvc.perform(post("/api/ressources/tracteurs").header("Authorization", "Bearer " + logistique.token())
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("reference", "TR-Affect", "immatriculation", "789TN" + System.nanoTime()))))
                .andReturn().getResponse().getContentAsString();
        String tracteurId = (String) objectMapper.readValue(tracteurJson, Map.class).get("id");

        Map<String, Object> requeteAffecter = Map.of("tourneeId", tourneeId, "ressourceId", tracteurId,
                "dateAffectation", "2026-12-20", "quantite", 500.0);
        String affectationJson = mockMvc.perform(post("/api/affectations").header("Authorization", "Bearer " + logistique.token())
                        .contentType("application/json").content(objectMapper.writeValueAsString(requeteAffecter)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String affectationId = (String) objectMapper.readValue(affectationJson, Map.class).get("idAffectation");

        mockMvc.perform(post("/api/affectations").header("Authorization", "Bearer " + logistique.token())
                        .contentType("application/json").content(objectMapper.writeValueAsString(requeteAffecter)))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/affectations/tournee/" + tourneeId).header("Authorization", "Bearer " + chef.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.idAffectation == '" + affectationId + "')]").exists());

        // Freed before the tournée took place: the affectation is cancelled, not "done".
        mockMvc.perform(post("/api/affectations/" + affectationId + "/liberer").header("Authorization", "Bearer " + logistique.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statutAffectation").value("ANNULEE"));
    }

    @Test
    void incidentSignalementEnforcesChefEquipeOwnershipAndResoudreAcceptsEitherAllowedRole() throws Exception {
        String demandeId = creerDemandeValidee();
        Compte chefProprietaire = creerCompteEtConnecter("CHEF_EQUIPE", "Chef", "Incident");
        Compte autreChef = creerCompteEtConnecter("CHEF_EQUIPE", "Chef", "AutreIncident");
        Compte rc = creerCompteEtConnecter("RESPONSABLE_COLLECTE", "RC", "Incident");
        Compte logistique = creerCompteEtConnecter("RESPONSABLE_LOGISTIQUE", "RL", "Incident");
        Compte agri = creerCompteEtConnecter("AGRICULTEUR", "Agri", "Incident");
        String tourneeId = planifier(rc.token(), chefProprietaire.id(), demandeId);

        Map<String, Object> requeteIncident = Map.of("tourneeId", tourneeId, "description", "Panne de tracteur", "gravite", "MOYENNE");

        mockMvc.perform(post("/api/incidents").header("Authorization", "Bearer " + autreChef.token())
                        .contentType("application/json").content(objectMapper.writeValueAsString(requeteIncident)))
                .andExpect(status().isForbidden());

        String corpsJson = mockMvc.perform(post("/api/incidents").header("Authorization", "Bearer " + chefProprietaire.token())
                        .contentType("application/json").content(objectMapper.writeValueAsString(requeteIncident)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statutIncident").value("OUVERT"))
                .andReturn().getResponse().getContentAsString();
        String incidentId = (String) objectMapper.readValue(corpsJson, Map.class).get("id");

        mockMvc.perform(get("/api/incidents/ouverts").header("Authorization", "Bearer " + agri.token()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/incidents/ouverts").header("Authorization", "Bearer " + logistique.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + incidentId + "')]").exists());

        mockMvc.perform(post("/api/incidents/" + incidentId + "/resoudre").header("Authorization", "Bearer " + logistique.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statutIncident").value("RESOLU"));
    }

    private String planifier(String rcToken, String chefEquipeId, String demandeId) throws Exception {
        Map<String, Object> requete = Map.of("chefEquipeId", chefEquipeId, "datePrevue", "2026-12-20", "demandeIds", java.util.List.of(demandeId));
        String corpsJson = mockMvc.perform(post("/api/tournees").header("Authorization", "Bearer " + rcToken)
                        .contentType("application/json").content(objectMapper.writeValueAsString(requete)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return (String) objectMapper.readValue(corpsJson, Map.class).get("id");
    }

    private String creerDemandeValidee() {
        String agriculteurId = "agri-fixture-" + System.nanoTime();
        Verger verger = vergerService.declarerVerger(agriculteurId, "Verger Fixture",
                new GeoJsonPoint(10.76, 34.74), 5.0, 1000.0);
        DemandeRecolte demande = demandeRecolteService.declarerRecolte(agriculteurId, verger.getId(),
                LocalDate.now().plusDays(5), 500.0, TypeRecolte.PLANIFIEE, "fixture");
        demandeRecolteService.valider(demande.getId(), "rc-fixture");
        return demande.getId();
    }

    private record Compte(String id, String token) {
    }

    private Compte creerCompteEtConnecter(String role, String nom, String prenom) throws Exception {
        String email = role.toLowerCase() + "-" + System.nanoTime() + "@example.com";
        String motDePasse = "motdepasse123";
        String id = switch (role) {
            case "AGRICULTEUR" -> compteService.creerAgriculteur(nom, prenom, email, "20000000", motDePasse, null, "Sfax").getId();
            case "CHEF_EQUIPE" -> compteService.creerChefEquipe(nom, prenom, email, "20000000", motDePasse, "CHEF-" + System.nanoTime()).getId();
            case "RESPONSABLE_COLLECTE" -> compteService.creerResponsableCollecte(nom, prenom, email, "20000000", motDePasse).getId();
            case "RESPONSABLE_LOGISTIQUE" -> compteService.creerResponsableLogistique(nom, prenom, email, "20000000", motDePasse).getId();
            default -> throw new IllegalArgumentException("Rôle de test non supporté: " + role);
        };

        String reponseJson = mockMvc.perform(post("/api/auth/login").contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "motDePasse", motDePasse))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        @SuppressWarnings("unchecked")
        Map<String, Object> reponse = objectMapper.readValue(reponseJson, Map.class);
        return new Compte(id, (String) reponse.get("token"));
    }
}
