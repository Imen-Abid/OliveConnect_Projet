package com.oliveconnect;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.oliveconnect.service.utilisateurs.CompteService;
import com.oliveconnect.service.vergers.NotificationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The ResponsableLogistique's use cases RL02-RL11 end to end through the HTTP
 * API. Every test creates its own resources, so the per-day availability
 * checks cannot collide with other data in the test database.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ResponsableLogistiqueUseCasesTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private CompteService compteService;
    @Autowired private NotificationService notificationService;

    private record Compte(String id, String token) {
    }

    @Test
    void rl06_rl08_rl09_rl10_theCalendarShowsTourneesAndSeveralResourcesAreAssignedAtOnce() throws Exception {
        Compte agri = compte("AGRICULTEUR", "Jlassi", "Rim");
        Compte rc = compte("RESPONSABLE_COLLECTE", "Collecte", "Rc");
        Compte rl = compte("RESPONSABLE_LOGISTIQUE", "Logistique", "Rl");
        Compte chef = compte("CHEF_EQUIPE", "Gharbi", "Sami");
        String vergerNom = "Verger RL06-" + System.nanoTime();
        LocalDate jour = LocalDate.now().plusDays(3);
        String tournee = tournee(agri, rc, chef, vergerNom, jour, 400.0);

        String ouvrier = ressource(rl, "ouvriers", Map.of("reference", "OUV-" + System.nanoTime(), "nom", "Ben Salah", "prenom", "Ali", "role", "Cueilleur"));
        String tracteur = tracteur(rl);
        String benne = ressource(rl, "bennes", Map.of("reference", "BN-" + System.nanoTime(), "capacite", 3000.0));
        String equipement = ressource(rl, "equipements", Map.of("reference", "EQ-" + System.nanoTime(), "type", "Peigne vibreur"));

        String periode = "/api/tournees/calendrier?debut=" + jour.minusDays(1) + "&fin=" + jour.plusDays(5);
        mockMvc.perform(get(periode).header("Authorization", bearer(rl)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + tournee + "')].vergers[0]").value(vergerNom))
                .andExpect(jsonPath("$[?(@.id == '" + tournee + "')].chefEquipeNom").value("Sami Gharbi"))
                .andExpect(jsonPath("$[?(@.id == '" + tournee + "')].quantitePrevue").value(400.0));
        mockMvc.perform(get(periode).header("Authorization", bearer(agri))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/tournees/calendrier?debut=" + jour + "&fin=" + jour.plusDays(90)).header("Authorization", bearer(rl)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/affectations/lot").header("Authorization", bearer(rl)).contentType("application/json")
                        .content(json(Map.of("tourneeId", tournee, "ressourceIds", List.of(ouvrier, tracteur, benne, equipement)))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].dateAffectation").value(jour.toString()));
        mockMvc.perform(get(periode).header("Authorization", bearer(rl)))
                .andExpect(jsonPath("$[?(@.id == '" + tournee + "')].ouvriers").value(1))
                .andExpect(jsonPath("$[?(@.id == '" + tournee + "')].tracteurs").value(1))
                .andExpect(jsonPath("$[?(@.id == '" + tournee + "')].bennes").value(1))
                .andExpect(jsonPath("$[?(@.id == '" + tournee + "')].equipements").value(1))
                .andExpect(jsonPath("$[?(@.id == '" + tournee + "')].capaciteBennes").value(3000.0));
    }

    @Test
    void rl07_aResourceIsBookedForADayNotForEver() throws Exception {
        Compte agri = compte("AGRICULTEUR", "Agri", "Rl07");
        Compte rc = compte("RESPONSABLE_COLLECTE", "Collecte", "Rc");
        Compte rl = compte("RESPONSABLE_LOGISTIQUE", "Logistique", "Rl");
        Compte chef = compte("CHEF_EQUIPE", "Chef", "Rl07");
        LocalDate lundi = LocalDate.now().plusDays(3);
        String tourneeLundi = tournee(agri, rc, chef, "Verger L-" + System.nanoTime(), lundi, 200.0);
        String autreLundi = tournee(agri, rc, chef, "Verger L2-" + System.nanoTime(), lundi, 200.0);
        String tourneeMercredi = tournee(agri, rc, chef, "Verger M-" + System.nanoTime(), lundi.plusDays(2), 200.0);
        String tracteur = tracteur(rl);

        affecter(rl, tourneeLundi, tracteur).andExpect(status().isCreated());
        // Same day, other tournée: refused. Another day: allowed (it used to be refused for ever).
        affecter(rl, autreLundi, tracteur).andExpect(status().isConflict());
        affecter(rl, tourneeMercredi, tracteur).andExpect(status().isCreated());

        mockMvc.perform(get("/api/ressources/disponibilite?date=" + lundi).header("Authorization", bearer(rl)))
                .andExpect(jsonPath("$[?(@.ressource.id == '" + tracteur + "')].libre").value(false))
                .andExpect(jsonPath("$[?(@.ressource.id == '" + tracteur + "')].tourneeId").value(tourneeLundi));
        mockMvc.perform(get("/api/ressources/disponibilite?date=" + lundi.plusDays(1)).header("Authorization", bearer(rl)))
                .andExpect(jsonPath("$[?(@.ressource.id == '" + tracteur + "')].libre").value(true));
        mockMvc.perform(get("/api/ressources/disponibilite?date=" + lundi).header("Authorization", bearer(agri)))
                .andExpect(status().isForbidden());
    }

    @Test
    void rl11_aResourceOutOfServiceCannotBeAssignedAndThePlannedTourneesAreWarned() throws Exception {
        Compte agri = compte("AGRICULTEUR", "Agri", "Rl11");
        Compte rc = compte("RESPONSABLE_COLLECTE", "Collecte", "Rc");
        Compte rl = compte("RESPONSABLE_LOGISTIQUE", "Logistique", "Rl");
        Compte chef = compte("CHEF_EQUIPE", "Chef", "Rl11");
        LocalDate jour = LocalDate.now().plusDays(4);
        String tournee = tournee(agri, rc, chef, "Verger P-" + System.nanoTime(), jour, 300.0);
        String autre = tournee(agri, rc, chef, "Verger Q-" + System.nanoTime(), jour.plusDays(1), 300.0);
        String tracteur = tracteur(rl);
        affecter(rl, tournee, tracteur).andExpect(status().isCreated());

        mockMvc.perform(put("/api/ressources/" + tracteur + "/disponibilite").header("Authorization", bearer(rl)).contentType("application/json")
                        .content(json(Map.of("disponible", false, "motif", "Panne hydraulique"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ressource.statutRessource").value("EN_MAINTENANCE"))
                .andExpect(jsonPath("$.ressource.motifIndisponibilite").value("Panne hydraulique"))
                .andExpect(jsonPath("$.tourneesImpactees[0].tourneeId").value(tournee));
        assertTrue(notificationService.listerPourUtilisateur(chef.id()).stream().anyMatch(n -> n.getTitre().equals("Ressource indisponible")));
        assertTrue(notificationService.listerPourUtilisateur(rc.id()).stream().anyMatch(n -> n.getMessage().contains("Panne hydraulique")));

        affecter(rl, autre, tracteur).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("maintenance")));
        mockMvc.perform(get("/api/ressources/disponibilite?date=" + jour.plusDays(10)).header("Authorization", bearer(rl)))
                .andExpect(jsonPath("$[?(@.ressource.id == '" + tracteur + "')].libre").value(false));

        // Back in service: still booked by its planned tournée.
        mockMvc.perform(put("/api/ressources/" + tracteur + "/disponibilite").header("Authorization", bearer(rl)).contentType("application/json")
                        .content(json(Map.of("disponible", true))))
                .andExpect(jsonPath("$.ressource.statutRessource").value("RESERVEE"))
                .andExpect(jsonPath("$.ressource.motifIndisponibilite").doesNotExist());
        affecter(rl, autre, tracteur).andExpect(status().isCreated());
    }

    @Test
    void rl02_rl05_resourcesCanBeEditedAndTheirHistoryFollowed() throws Exception {
        Compte agri = compte("AGRICULTEUR", "Agri", "Rl03");
        Compte rc = compte("RESPONSABLE_COLLECTE", "Collecte", "Rc");
        Compte rl = compte("RESPONSABLE_LOGISTIQUE", "Logistique", "Rl");
        Compte chef = compte("CHEF_EQUIPE", "Chef", "Rl03");
        String ouvrier = ressource(rl, "ouvriers", Map.of("reference", "OUV-" + System.nanoTime(), "nom", "Ben", "prenom", "Ali", "role", "Cueilleur"));
        String benne = ressource(rl, "bennes", Map.of("reference", "BN-" + System.nanoTime(), "capacite", 2000.0));

        mockMvc.perform(put("/api/ressources/" + ouvrier).header("Authorization", bearer(rl)).contentType("application/json")
                        .content(json(Map.of("nom", "Ben Salah", "role", "Chauffeur"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nom").value("Ben Salah"))
                .andExpect(jsonPath("$.prenom").value("Ali"))
                .andExpect(jsonPath("$.role").value("Chauffeur"));
        mockMvc.perform(put("/api/ressources/" + benne).header("Authorization", bearer(rl)).contentType("application/json")
                        .content(json(Map.of("capacite", 3500.0))))
                .andExpect(jsonPath("$.capacite").value(3500.0));
        mockMvc.perform(put("/api/ressources/" + benne).header("Authorization", bearer(rl)).contentType("application/json")
                        .content(json(Map.of("capacite", -1.0))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/ressources/" + benne).header("Authorization", bearer(rc)).contentType("application/json")
                        .content(json(Map.of("capacite", 1.0))))
                .andExpect(status().isForbidden());

        LocalDate jour = LocalDate.now().plusDays(6);
        String tournee = tournee(agri, rc, chef, "Verger H-" + System.nanoTime(), jour, 100.0);
        affecter(rl, tournee, benne).andExpect(status().isCreated());
        mockMvc.perform(get("/api/ressources/" + benne + "/historique").header("Authorization", bearer(rl)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].tourneeId").value(tournee))
                .andExpect(jsonPath("$[0].datePrevue").value(jour.toString()))
                .andExpect(jsonPath("$[0].statutAffectation").value("PLANIFIEE"));
    }

    @Test
    void rl09_closingATourneeFreesItsResources() throws Exception {
        Compte agri = compte("AGRICULTEUR", "Agri", "Rl09");
        Compte rc = compte("RESPONSABLE_COLLECTE", "Collecte", "Rc");
        Compte rl = compte("RESPONSABLE_LOGISTIQUE", "Logistique", "Rl");
        Compte chef = compte("CHEF_EQUIPE", "Chef", "Rl09");
        String tournee = tournee(agri, rc, chef, "Verger C-" + System.nanoTime(), LocalDate.now(), 100.0);
        String benne = ressource(rl, "bennes", Map.of("reference", "BN-" + System.nanoTime(), "capacite", 2000.0));
        affecter(rl, tournee, benne).andExpect(status().isCreated());

        mockMvc.perform(post("/api/tournees/" + tournee + "/demarrer").header("Authorization", bearer(chef))).andExpect(status().isOk());
        mockMvc.perform(get("/api/affectations/tournee/" + tournee).header("Authorization", bearer(rl)))
                .andExpect(jsonPath("$[0].statutAffectation").value("EN_COURS"));
        mockMvc.perform(post("/api/tournees/" + tournee + "/cloturer").header("Authorization", bearer(chef))).andExpect(status().isOk());
        mockMvc.perform(get("/api/affectations/tournee/" + tournee).header("Authorization", bearer(rl)))
                .andExpect(jsonPath("$[0].statutAffectation").value("TERMINEE"));
        mockMvc.perform(get("/api/ressources/disponibilite").header("Authorization", bearer(rl)))
                .andExpect(jsonPath("$[?(@.ressource.id == '" + benne + "')].ressource.statutRessource").value("DISPONIBLE"));
        // A finished tournée takes no more resources.
        String autreBenne = ressource(rl, "bennes", Map.of("reference", "BN-" + System.nanoTime(), "capacite", 2000.0));
        affecter(rl, tournee, autreBenne).andExpect(status().isConflict());
    }

    // ---------- helpers ----------

    private String tournee(Compte agri, Compte rc, Compte chef, String vergerNom, LocalDate jour, double quantite) throws Exception {
        String verger = idDe(mockMvc.perform(post("/api/vergers").header("Authorization", bearer(agri)).contentType("application/json")
                        .content(json(Map.of("nom", vergerNom, "longitude", 10.76, "latitude", 34.74, "superficie", 5.0, "rendementEstime", 1000.0))))
                .andExpect(status().isCreated()));
        String demande = idDe(mockMvc.perform(post("/api/demandes-recolte").header("Authorization", bearer(agri)).contentType("application/json")
                        .content(json(Map.of("vergerId", verger, "dateSouhaitee", jour.toString(), "quantiteEstimee", quantite, "typeRecolte", "PLANIFIEE"))))
                .andExpect(status().isCreated()));
        mockMvc.perform(post("/api/demandes-recolte/" + demande + "/valider").header("Authorization", bearer(rc))).andExpect(status().isOk());
        return idDe(mockMvc.perform(post("/api/tournees").header("Authorization", bearer(rc)).contentType("application/json")
                        .content(json(Map.of("chefEquipeId", chef.id(), "datePrevue", jour.toString(), "demandeIds", List.of(demande)))))
                .andExpect(status().isCreated()));
    }

    private String tracteur(Compte rl) throws Exception {
        long n = System.nanoTime();
        return ressource(rl, "tracteurs", Map.of("reference", "TR-" + n, "immatriculation", n + " TN"));
    }

    private String ressource(Compte rl, String type, Map<String, Object> corps) throws Exception {
        return idDe(mockMvc.perform(post("/api/ressources/" + type).header("Authorization", bearer(rl))
                .contentType("application/json").content(json(corps))).andExpect(status().isCreated()));
    }

    private ResultActions affecter(Compte rl, String tournee, String ressource) throws Exception {
        return mockMvc.perform(post("/api/affectations").header("Authorization", bearer(rl)).contentType("application/json")
                .content(json(Map.of("tourneeId", tournee, "ressourceId", ressource))));
    }

    private Compte compte(String role, String nom, String prenom) throws Exception {
        long n = System.nanoTime();
        String email = role.toLowerCase() + "-" + n + "@example.com";
        String motDePasse = "motdepasse123";
        String id = switch (role) {
            case "AGRICULTEUR" -> compteService.creerAgriculteur(nom, prenom, email, "20000000", motDePasse, null, "Sfax").getId();
            case "CHEF_EQUIPE" -> compteService.creerChefEquipe(nom, prenom, email, "20000000", motDePasse, "CHEF-" + n).getId();
            case "RESPONSABLE_COLLECTE" -> compteService.creerResponsableCollecte(nom, prenom, email, "20000000", motDePasse).getId();
            case "RESPONSABLE_LOGISTIQUE" -> compteService.creerResponsableLogistique(nom, prenom, email, "20000000", motDePasse).getId();
            default -> throw new IllegalArgumentException(role);
        };
        String reponse = mockMvc.perform(post("/api/auth/login").contentType("application/json")
                        .content(json(Map.of("email", email, "motDePasse", motDePasse))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return new Compte(id, (String) objectMapper.readValue(reponse, Map.class).get("token"));
    }

    private String idDe(ResultActions resultat) throws Exception {
        return (String) objectMapper.readValue(resultat.andReturn().getResponse().getContentAsString(), Map.class).get("id");
    }

    private String json(Object valeur) throws Exception {
        return objectMapper.writeValueAsString(valeur);
    }

    private static String bearer(Compte compte) {
        return "Bearer " + compte.token();
    }
}
