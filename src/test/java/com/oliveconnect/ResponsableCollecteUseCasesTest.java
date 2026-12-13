package com.oliveconnect;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.oliveconnect.entity.enums.StatutRessource;
import com.oliveconnect.entity.planification.Benne;
import com.oliveconnect.entity.vergers.Notification;
import com.oliveconnect.repository.planification.RessourceRepository;
import com.oliveconnect.service.planification.AffectationService;
import com.oliveconnect.service.planification.RessourceService;
import com.oliveconnect.service.planification.TourneeService;
import com.oliveconnect.service.utilisateurs.CompteService;
import com.oliveconnect.service.vergers.NotificationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The ResponsableCollecte's use cases (RC07-RC15) end to end, through the HTTP
 * API so that both the behaviour and who may call it are covered. The test
 * database keeps data between runs, so every assertion targets this test's own
 * records (by id), never global counts.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ResponsableCollecteUseCasesTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private CompteService compteService;
    @Autowired private RessourceService ressourceService;
    @Autowired private AffectationService affectationService;
    @Autowired private TourneeService tourneeService;
    @Autowired private RessourceRepository ressourceRepository;
    @Autowired private NotificationService notificationService;

    private record Compte(String id, String token) {
    }

    @Test
    void rc10_validatedDemandesAreListedWithNamesAndCanOnlyBePlannedOnce() throws Exception {
        Compte agri = compte("AGRICULTEUR", "Trabelsi", "Salah");
        Compte rc = compte("RESPONSABLE_COLLECTE", "Collecte", "Rc");
        Compte chef = compte("CHEF_EQUIPE", "Gharbi", "Nabil");
        String verger = verger(agri, "Verger RC10-" + System.nanoTime());
        String demande = demandeValidee(agri, rc, verger, "PLANIFIEE", 3, 400.0);

        mockMvc.perform(get("/api/demandes-recolte/a-planifier").header("Authorization", bearer(rc)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + demande + "')].agriculteurNom").value("Salah Trabelsi"))
                .andExpect(jsonPath("$[?(@.id == '" + demande + "')].vergerNom").exists());
        mockMvc.perform(get("/api/demandes-recolte/a-planifier").header("Authorization", bearer(agri)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/tournees/chefs-equipe").header("Authorization", bearer(rc)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + chef.id() + "')].nom").value("Gharbi"))
                .andExpect(jsonPath("$[0].email").doesNotExist());

        // Not a chef d'équipe, or a date in the past: refused.
        planifier(rc, agri.id(), LocalDate.now().plusDays(2), List.of(demande)).andExpect(status().isBadRequest());
        planifier(rc, chef.id(), LocalDate.now().minusDays(1), List.of(demande)).andExpect(status().isBadRequest());

        String tournee = idDe(planifier(rc, chef.id(), LocalDate.now().plusDays(2), List.of(demande)).andExpect(status().isCreated()));
        mockMvc.perform(get("/api/demandes-recolte/a-planifier").header("Authorization", bearer(rc)))
                .andExpect(jsonPath("$[?(@.id == '" + demande + "')]").isEmpty());
        // Used to succeed: the same demande ended up in two tournées.
        planifier(rc, chef.id(), LocalDate.now().plusDays(4), List.of(demande)).andExpect(status().isConflict());

        assertTrue(notifications(chef.id()).stream().anyMatch(n -> n.getTitre().equals("Nouvelle tournée")),
                "the chef d'équipe is told about the tournée");
        assertNotNull(tournee);
    }

    @Test
    void rc08_pendingDemandesComeUrgentFirstAndVergersAreRankedWithReasons() throws Exception {
        Compte agri = compte("AGRICULTEUR", "Ben Ali", "Hela");
        Compte rc = compte("RESPONSABLE_COLLECTE", "Collecte", "Rc");
        String vergerCalme = verger(agri, "Verger Calme-" + System.nanoTime());
        String vergerUrgent = verger(agri, "Verger Urgent-" + System.nanoTime());
        String planifiee = demande(agri, vergerCalme, "PLANIFIEE", 20, 300.0);
        String urgente = demande(agri, vergerUrgent, "URGENTE", 1, 300.0);

        List<Map<String, Object>> enAttente = liste(mockMvc.perform(get("/api/demandes-recolte/en-attente").header("Authorization", bearer(rc))));
        List<String> ordre = enAttente.stream().map(d -> (String) d.get("id")).filter(id -> id.equals(planifiee) || id.equals(urgente)).toList();
        assertEquals(List.of(urgente, planifiee), ordre, "urgent demandes are reviewed first");

        List<Map<String, Object>> priorites = liste(mockMvc.perform(get("/api/vergers/priorites").header("Authorization", bearer(rc)))
                .andExpect(status().isOk()));
        List<String> rang = priorites.stream().map(p -> (String) p.get("vergerId")).filter(id -> id.equals(vergerCalme) || id.equals(vergerUrgent)).toList();
        assertEquals(List.of(vergerUrgent, vergerCalme), rang);
        Map<String, Object> urgent = priorites.stream().filter(p -> vergerUrgent.equals(p.get("vergerId"))).findFirst().orElseThrow();
        assertEquals("Hela Ben Ali", urgent.get("agriculteurNom"));
        assertTrue(urgent.get("motifs").toString().contains("urgente"), urgent.get("motifs").toString());

        mockMvc.perform(get("/api/vergers/priorites").header("Authorization", bearer(agri))).andExpect(status().isForbidden());
    }

    @Test
    void rc09_rc15_aPlannedTourneeCanBeReorganisedThenCancelledAndReleasesItsResources() throws Exception {
        Compte agri = compte("AGRICULTEUR", "Agri", "Rc15");
        Compte rc = compte("RESPONSABLE_COLLECTE", "Collecte", "Rc");
        Compte chef1 = compte("CHEF_EQUIPE", "Chef", "Un");
        Compte chef2 = compte("CHEF_EQUIPE", "Chef", "Deux");
        Compte rl = compte("RESPONSABLE_LOGISTIQUE", "Logistique", "Rl");
        String verger = verger(agri, "Verger RC15-" + System.nanoTime());
        String d1 = demandeValidee(agri, rc, verger, "PLANIFIEE", 5, 400.0);
        String d2 = demandeValidee(agri, rc, verger, "URGENTE", 1, 250.0);

        String tournee = idDe(planifier(rc, chef1.id(), LocalDate.now().plusDays(5), List.of(d1)).andExpect(status().isCreated()));

        // RC15: an urgent demande arrives -- add it, bring the date forward, hand over to another chef.
        LocalDate avancee = LocalDate.now().plusDays(1);
        mockMvc.perform(put("/api/tournees/" + tournee).header("Authorization", bearer(rc)).contentType("application/json")
                        .content(json(Map.of("chefEquipeId", chef2.id(), "datePrevue", avancee.toString(), "demandeIds", List.of(d1, d2)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.datePrevue").value(avancee.toString()))
                .andExpect(jsonPath("$.chefEquipeId").value(chef2.id()))
                .andExpect(jsonPath("$.quantiteTotale").value(650.0))
                .andExpect(jsonPath("$.quantiteEstimee").value(650.0));
        assertTrue(notifications(chef1.id()).stream().anyMatch(n -> n.getTitre().equals("Tournée retirée")));
        mockMvc.perform(get("/api/tournees/" + tournee + "/demandes").header("Authorization", bearer(rc)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].agriculteurNom").value("Rc15 Agri"));

        // Remove d1: it goes back to "à planifier".
        mockMvc.perform(put("/api/tournees/" + tournee).header("Authorization", bearer(rc)).contentType("application/json")
                        .content(json(Map.of("chefEquipeId", chef2.id(), "datePrevue", avancee.toString(), "demandeIds", List.of(d2)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantiteTotale").value(250.0));
        mockMvc.perform(get("/api/demandes-recolte/a-planifier").header("Authorization", bearer(rc)))
                .andExpect(jsonPath("$[?(@.id == '" + d1 + "')]").exists());

        // The logistique affected a benne; cancelling gives it back.
        Benne benne = ressourceService.creerBenne("BN-RC15-" + System.nanoTime(), 2000.0);
        affectationService.affecter(tournee, benne.getId(), avancee, 1.0);
        assertEquals(StatutRessource.RESERVEE, ressourceRepository.findById(benne.getId()).orElseThrow().getStatutRessource());

        mockMvc.perform(post("/api/tournees/" + tournee + "/annuler").header("Authorization", bearer(rc)).contentType("application/json")
                        .content(json(Map.of("motif", "Pluie annoncée"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statutTournee").value("ANNULEE"));
        assertEquals(StatutRessource.DISPONIBLE, ressourceRepository.findById(benne.getId()).orElseThrow().getStatutRessource());
        mockMvc.perform(get("/api/demandes-recolte/a-planifier").header("Authorization", bearer(rc)))
                .andExpect(jsonPath("$[?(@.id == '" + d2 + "')]").exists());
        assertTrue(notifications(rl.id()).stream().anyMatch(n -> n.getTitre().equals("Tournée annulée") && n.getMessage().contains("Pluie annoncée")));

        // Neither can be done once it's no longer PLANIFIEE.
        mockMvc.perform(put("/api/tournees/" + tournee).header("Authorization", bearer(rc)).contentType("application/json")
                        .content(json(Map.of("chefEquipeId", chef2.id(), "datePrevue", avancee.toString(), "demandeIds", List.of(d2)))))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/tournees/" + tournee + "/annuler").header("Authorization", bearer(rc)))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/tournees/" + tournee + "/annuler").header("Authorization", bearer(chef2)))
                .andExpect(status().isForbidden());
    }

    @Test
    void rc12_rc13_theRcAsksTheLogistiqueForResourcesAndFollowsTheTourneeIncludingIncidents() throws Exception {
        Compte agri = compte("AGRICULTEUR", "Agri", "Rc12");
        Compte rc = compte("RESPONSABLE_COLLECTE", "Collecte", "Rc");
        Compte chef = compte("CHEF_EQUIPE", "Chef", "Rc12");
        Compte rl = compte("RESPONSABLE_LOGISTIQUE", "Logistique", "Rc12");
        String verger = verger(agri, "Verger RC12-" + System.nanoTime());
        String demande = demandeValidee(agri, rc, verger, "PLANIFIEE", 3, 500.0);
        String tournee = idDe(planifier(rc, chef.id(), LocalDate.now().plusDays(3), List.of(demande)).andExpect(status().isCreated()));

        assertTrue(notifications(rl.id()).stream().anyMatch(n -> n.getTitre().equals("Tournée à équiper")),
                "the logistique hears about a new tournée to equip");

        mockMvc.perform(post("/api/tournees/" + tournee + "/demander-ressources").header("Authorization", bearer(rc))
                        .contentType("application/json").content(json(Map.of("message", "2 bennes de 3 t et 4 ouvriers"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responsablesNotifies").isNumber());
        assertTrue(notifications(rl.id()).stream().anyMatch(n -> n.getTitre().equals("Demande de ressources")
                && n.getMessage().contains("2 bennes de 3 t et 4 ouvriers")));
        mockMvc.perform(post("/api/tournees/" + tournee + "/demander-ressources").header("Authorization", bearer(rc))
                        .contentType("application/json").content(json(Map.of("message", " "))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/incidents/tournee/" + tournee).header("Authorization", bearer(rc)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/affectations/tournee/" + tournee).header("Authorization", bearer(rc)))
                .andExpect(status().isOk());
    }

    @Test
    void rc14_performancesReportYieldDelaysAndBenneFillRate() throws Exception {
        Compte agri = compte("AGRICULTEUR", "Agri", "Rc14");
        Compte rc = compte("RESPONSABLE_COLLECTE", "Collecte", "Rc");
        Compte chef = compte("CHEF_EQUIPE", "Chef", "Rc14");
        String verger = verger(agri, "Verger RC14-" + System.nanoTime());
        String demande = demandeValidee(agri, rc, verger, "PLANIFIEE", 0, 800.0);
        String tournee = idDe(planifier(rc, chef.id(), LocalDate.now(), List.of(demande)).andExpect(status().isCreated()));

        Benne benne = ressourceService.creerBenne("BN-RC14-" + System.nanoTime(), 1000.0);
        affectationService.affecter(tournee, benne.getId(), LocalDate.now(), 1.0);
        tourneeService.demarrerTournee(tournee, chef.id());
        tourneeService.enregistrerQuantiteRecoltee(tournee, chef.id(), 600.0);
        tourneeService.cloturerTournee(tournee, chef.id());

        List<Map<String, Object>> lignes = castListe(objectMapper.readValue(
                mockMvc.perform(get("/api/tournees/performances").header("Authorization", bearer(rc)))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.tourneesTerminees").isNumber())
                        .andReturn().getResponse().getContentAsString(), Map.class).get("tournees"));
        Map<String, Object> ligne = lignes.stream().filter(l -> tournee.equals(l.get("tourneeId"))).findFirst().orElseThrow();
        assertEquals(800.0, ((Number) ligne.get("quantiteEstimee")).doubleValue());
        assertEquals(600.0, ((Number) ligne.get("quantiteCollectee")).doubleValue());
        assertEquals(75.0, ((Number) ligne.get("rendement")).doubleValue(), "600 collected of 800 planned");
        assertEquals(60.0, ((Number) ligne.get("tauxRemplissage")).doubleValue(), "600 kg in a 1000 kg benne");
        assertEquals(0, ((Number) ligne.get("retardDemarrageJours")).intValue(), "started on the planned day");
        assertNotNull(ligne.get("dureeHeures"));
        assertEquals("Rc14 Chef", ligne.get("chefEquipeNom"));

        mockMvc.perform(get("/api/tournees/performances").header("Authorization", bearer(chef))).andExpect(status().isForbidden());
    }

    // ---- helpers ----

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

    private String verger(Compte agri, String nom) throws Exception {
        return idDe(mockMvc.perform(post("/api/vergers").header("Authorization", bearer(agri)).contentType("application/json")
                        .content(json(Map.of("nom", nom, "longitude", 10.76, "latitude", 34.74, "superficie", 5.0, "rendementEstime", 1000.0))))
                .andExpect(status().isCreated()));
    }

    private String demande(Compte agri, String vergerId, String type, int dansJours, double quantite) throws Exception {
        Map<String, Object> corps = new HashMap<>(Map.of("vergerId", vergerId, "dateSouhaitee", LocalDate.now().plusDays(dansJours).toString(),
                "quantiteEstimee", quantite, "typeRecolte", type));
        return idDe(mockMvc.perform(post("/api/demandes-recolte").header("Authorization", bearer(agri)).contentType("application/json")
                .content(json(corps))).andExpect(status().isCreated()));
    }

    private String demandeValidee(Compte agri, Compte rc, String vergerId, String type, int dansJours, double quantite) throws Exception {
        String id = demande(agri, vergerId, type, dansJours, quantite);
        mockMvc.perform(post("/api/demandes-recolte/" + id + "/valider").header("Authorization", bearer(rc))).andExpect(status().isOk());
        return id;
    }

    private ResultActions planifier(Compte rc, String chefId, LocalDate date, List<String> demandes) throws Exception {
        return mockMvc.perform(post("/api/tournees").header("Authorization", bearer(rc)).contentType("application/json")
                .content(json(Map.of("chefEquipeId", chefId, "datePrevue", date.toString(), "demandeIds", demandes))));
    }

    private List<Notification> notifications(String utilisateurId) {
        return notificationService.listerPourUtilisateur(utilisateurId);
    }

    private String idDe(ResultActions resultat) throws Exception {
        return (String) objectMapper.readValue(resultat.andReturn().getResponse().getContentAsString(), Map.class).get("id");
    }

    private List<Map<String, Object>> liste(ResultActions resultat) throws Exception {
        return castListe(objectMapper.readValue(resultat.andReturn().getResponse().getContentAsString(), List.class));
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> castListe(Object valeur) {
        return new ArrayList<>((List<Map<String, Object>>) valeur);
    }

    private String json(Object valeur) throws Exception {
        return objectMapper.writeValueAsString(valeur);
    }

    private static String bearer(Compte compte) {
        return "Bearer " + compte.token();
    }
}
