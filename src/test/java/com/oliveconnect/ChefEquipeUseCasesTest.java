package com.oliveconnect;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.oliveconnect.entity.enums.StatutVerger;
import com.oliveconnect.repository.vergers.VergerRepository;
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

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The chef d'équipe's use cases CE03/CE04 (vergers of a tournée and their
 * characteristics) and CE06/CE07/CE08 (progress, quantity and status verger by
 * verger), end to end through the HTTP API. Like ResponsableCollecteUseCasesTest,
 * every assertion targets this test's own records.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ChefEquipeUseCasesTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private CompteService compteService;
    @Autowired private NotificationService notificationService;
    @Autowired private VergerRepository vergerRepository;

    private record Compte(String id, String token) {
    }

    @Test
    void ce03_ce04_theChefSeesTheVergersOfOwnTourneesOnly() throws Exception {
        Compte agri = compte("AGRICULTEUR", "Trabelsi", "Mouna");
        Compte rc = compte("RESPONSABLE_COLLECTE", "Collecte", "Rc");
        Compte chef = compte("CHEF_EQUIPE", "Gharbi", "Sami");
        Compte autreChef = compte("CHEF_EQUIPE", "Autre", "Chef");
        String verger = verger(agri, "Verger CE04-" + System.nanoTime());
        String demande = demandeValidee(agri, rc, verger, 300.0);
        String tournee = planifier(rc, chef, List.of(demande));

        mockMvc.perform(get("/api/tournees/" + tournee + "/suivi").header("Authorization", bearer(chef)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.collectesTotal").value(1))
                .andExpect(jsonPath("$.collectes[0].vergerId").value(verger))
                .andExpect(jsonPath("$.collectes[0].agriculteurNom").value("Mouna Trabelsi"))
                .andExpect(jsonPath("$.collectes[0].agriculteurTelephone").value("20000000"))
                .andExpect(jsonPath("$.collectes[0].superficie").value(5.0))
                .andExpect(jsonPath("$.collectes[0].longitude").value(10.76))
                .andExpect(jsonPath("$.collectes[0].quantiteEstimee").value(300.0))
                .andExpect(jsonPath("$.collectes[0].statut").value("A_FAIRE"));

        // Another chef d'équipe can read neither the follow-up nor the demandes.
        mockMvc.perform(get("/api/tournees/" + tournee + "/suivi").header("Authorization", bearer(autreChef)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/tournees/" + tournee + "/demandes").header("Authorization", bearer(autreChef)))
                .andExpect(status().isForbidden());
        // The responsable collecte follows every tournée (RC13); an agriculteur does not.
        mockMvc.perform(get("/api/tournees/" + tournee + "/suivi").header("Authorization", bearer(rc)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/tournees/" + tournee + "/suivi").header("Authorization", bearer(agri)))
                .andExpect(status().isForbidden());
    }

    @Test
    void ce06_ce07_ce08_progressQuantityAndStatusVergerByVerger() throws Exception {
        Compte agri = compte("AGRICULTEUR", "Ben Salah", "Ali");
        Compte rc = compte("RESPONSABLE_COLLECTE", "Collecte", "Rc");
        Compte chef = compte("CHEF_EQUIPE", "Chef", "Terrain");
        Compte autreChef = compte("CHEF_EQUIPE", "Autre", "Chef");
        long n = System.nanoTime();
        String vergerA = verger(agri, "Verger A-" + n);
        String vergerB = verger(agri, "Verger B-" + n);
        String vergerC = verger(agri, "Verger C-" + n);
        String demandeA = demandeValidee(agri, rc, vergerA, 300.0);
        String demandeB = demandeValidee(agri, rc, vergerB, 200.0);
        String demandeC = demandeValidee(agri, rc, vergerC, 100.0);
        String tournee = planifier(rc, chef, List.of(demandeA, demandeB, demandeC));
        String base = "/api/tournees/" + tournee;

        // Nothing can be reported before the tournée starts.
        mockMvc.perform(post(base + "/collectes/" + demandeA + "/commencer").header("Authorization", bearer(chef)))
                .andExpect(status().isConflict());
        mockMvc.perform(post(base + "/demarrer").header("Authorization", bearer(chef))).andExpect(status().isOk());
        assertEquals(StatutVerger.DISPONIBLE, statut(vergerA), "starting the tournée no longer moves every verger at once");

        // CE08: verger A starts, then finishes with its own quantity (CE07).
        mockMvc.perform(post(base + "/collectes/" + demandeA + "/commencer").header("Authorization", bearer(chef)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.collectes[0].statut").value("EN_COURS"));
        assertEquals(StatutVerger.EN_COURS_RECOLTE, statut(vergerA));
        assertEquals(StatutVerger.DISPONIBLE, statut(vergerB));
        mockMvc.perform(post(base + "/collectes/" + demandeA + "/commencer").header("Authorization", bearer(chef)))
                .andExpect(status().isConflict());
        mockMvc.perform(post(base + "/collectes/" + demandeA + "/terminer").header("Authorization", bearer(autreChef))
                .contentType("application/json").content(json(Map.of("quantiteRecoltee", 280.0))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(base + "/collectes/" + demandeA + "/terminer").header("Authorization", bearer(chef))
                .contentType("application/json").content(json(Map.of("quantiteRecoltee", -5.0))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post(base + "/collectes/" + demandeA + "/terminer").header("Authorization", bearer(chef))
                        .contentType("application/json").content(json(Map.of("quantiteRecoltee", 280.0, "commentaire", "Olives saines"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.collectes[0].statut").value("TERMINEE"))
                .andExpect(jsonPath("$.collectes[0].quantiteRecoltee").value(280.0))
                .andExpect(jsonPath("$.quantiteTotale").value(280.0))
                .andExpect(jsonPath("$.quantiteEstimee").value(600.0))
                .andExpect(jsonPath("$.collectesTerminees").value(1));
        assertEquals(StatutVerger.RECOLTE_TERMINEE, statut(vergerA));
        assertTrue(notificationService.listerPourUtilisateur(agri.id()).stream().anyMatch(x -> x.getTitre().equals("Récolte terminée")));

        // CE06: verger C cannot be collected; its demande goes back to the RC.
        mockMvc.perform(post(base + "/collectes/" + demandeA + "/non-realisee").header("Authorization", bearer(chef))
                .contentType("application/json").content(json(Map.of("message", "trop tard"))))
                .andExpect(status().isConflict());
        mockMvc.perform(post(base + "/collectes/" + demandeC + "/non-realisee").header("Authorization", bearer(chef))
                .contentType("application/json").content(json(Map.of("message", " "))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post(base + "/collectes/" + demandeC + "/non-realisee").header("Authorization", bearer(chef))
                        .contentType("application/json").content(json(Map.of("message", "Accès bloqué par la pluie"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.collectes[2].statut").value("NON_REALISEE"))
                .andExpect(jsonPath("$.quantiteEstimee").value(500.0));
        mockMvc.perform(get("/api/demandes-recolte/a-planifier").header("Authorization", bearer(rc)))
                .andExpect(jsonPath("$[?(@.id == '" + demandeC + "')]").isNotEmpty());
        assertTrue(notificationService.listerPourUtilisateur(rc.id()).stream().anyMatch(x -> x.getTitre().equals("Collecte à replanifier")));

        // CE06: a progress message reaches the responsables collecte and stays in the journal.
        mockMvc.perform(post(base + "/avancement").header("Authorization", bearer(chef))
                        .contentType("application/json").content(json(Map.of("message", "Verger A fini, on passe au B"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responsablesNotifies").isNumber());
        assertTrue(notificationService.listerPourUtilisateur(rc.id()).stream()
                .anyMatch(x -> x.getMessage().equals("Verger A fini, on passe au B")));
        mockMvc.perform(get(base + "/suivi").header("Authorization", bearer(rc)))
                .andExpect(jsonPath("$.journal[?(@.message == 'Verger A fini, on passe au B')].automatique").value(false));

        // CE10: closing collects what is left (B), not what was declared not done (C).
        mockMvc.perform(post(base + "/cloturer").header("Authorization", bearer(chef))).andExpect(status().isOk());
        assertEquals(StatutVerger.RECOLTE_TERMINEE, statut(vergerB));
        assertNotEquals(StatutVerger.RECOLTE_TERMINEE, statut(vergerC));
        mockMvc.perform(get(base + "/suivi").header("Authorization", bearer(chef)))
                .andExpect(jsonPath("$.statutTournee").value("TERMINEE"))
                .andExpect(jsonPath("$.collectes[1].statut").value("TERMINEE"))
                .andExpect(jsonPath("$.quantiteTotale").value(280.0));
        mockMvc.perform(post(base + "/collectes/" + demandeB + "/terminer").header("Authorization", bearer(chef))
                .contentType("application/json").content(json(Map.of("quantiteRecoltee", 150.0))))
                .andExpect(status().isConflict());
    }

    private StatutVerger statut(String vergerId) {
        return vergerRepository.findById(vergerId).orElseThrow().getStatutVerger();
    }

    private Compte compte(String role, String nom, String prenom) throws Exception {
        long n = System.nanoTime();
        String email = role.toLowerCase() + "-" + n + "@example.com";
        String motDePasse = "motdepasse123";
        String id = switch (role) {
            case "AGRICULTEUR" -> compteService.creerAgriculteur(nom, prenom, email, "20000000", motDePasse, null, "Sfax").getId();
            case "CHEF_EQUIPE" -> compteService.creerChefEquipe(nom, prenom, email, "20000000", motDePasse, "CHEF-" + n).getId();
            case "RESPONSABLE_COLLECTE" -> compteService.creerResponsableCollecte(nom, prenom, email, "20000000", motDePasse).getId();
            default -> throw new IllegalArgumentException(role);
        };
        String reponse = mockMvc.perform(post("/api/auth/login").contentType("application/json")
                        .content(json(Map.of("email", email, "motDePasse", motDePasse))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return new Compte(id, (String) objectMapper.readValue(reponse, Map.class).get("token"));
    }

    private String verger(Compte agri, String nom) throws Exception {
        return idDe(mockMvc.perform(post("/api/vergers").header("Authorization", bearer(agri)).contentType("application/json")
                        .content(json(Map.of("nom", nom, "longitude", 10.76, "latitude", 34.74, "superficie", 5.0, "rendementEstime", 1000.0))))
                .andExpect(status().isCreated()));
    }

    private String demandeValidee(Compte agri, Compte rc, String vergerId, double quantite) throws Exception {
        String id = idDe(mockMvc.perform(post("/api/demandes-recolte").header("Authorization", bearer(agri)).contentType("application/json")
                        .content(json(Map.of("vergerId", vergerId, "dateSouhaitee", LocalDate.now().plusDays(3).toString(),
                                "quantiteEstimee", quantite, "typeRecolte", "PLANIFIEE"))))
                .andExpect(status().isCreated()));
        mockMvc.perform(post("/api/demandes-recolte/" + id + "/valider").header("Authorization", bearer(rc))).andExpect(status().isOk());
        return id;
    }

    private String planifier(Compte rc, Compte chef, List<String> demandes) throws Exception {
        return idDe(mockMvc.perform(post("/api/tournees").header("Authorization", bearer(rc)).contentType("application/json")
                        .content(json(Map.of("chefEquipeId", chef.id(), "datePrevue", LocalDate.now().plusDays(1).toString(),
                                "demandeIds", demandes))))
                .andExpect(status().isCreated()));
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
