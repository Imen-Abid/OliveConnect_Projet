package com.oliveconnect;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.oliveconnect.entity.enums.QualiteOlives;
import com.oliveconnect.entity.enums.StatutTournee;
import com.oliveconnect.entity.planification.Tournee;
import com.oliveconnect.entity.pressoirs.Pressoir;
import com.oliveconnect.entity.pressoirs.Reception;
import com.oliveconnect.repository.planification.TourneeRepository;
import com.oliveconnect.service.pressoirs.PressoirService;
import com.oliveconnect.service.pressoirs.ReceptionService;
import com.oliveconnect.service.utilisateurs.CompteService;
import com.oliveconnect.service.vergers.NotificationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDate;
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
 * The responsable du pressoir's use cases RP02-RP10, end to end through the HTTP
 * API: deliveries announced by the planned tournées, reception from that list,
 * weighing per verger, quality checks, history, daily capacity and performance.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ResponsablePressoirUseCasesTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private CompteService compteService;
    @Autowired private NotificationService notificationService;
    @Autowired private PressoirService pressoirService;
    @Autowired private ReceptionService receptionService;
    @Autowired private TourneeRepository tourneeRepository;

    private record Compte(String id, String token) {
    }

    @Test
    void rp02_rp03_rp04_rp05_rp06_rp07_deliveriesAreReceivedFromTheirTourneeVergerByVerger() throws Exception {
        Compte agriA = compte("AGRICULTEUR", "Trabelsi", "Mouna");
        Compte agriB = compte("AGRICULTEUR", "Ben Salah", "Ali");
        Compte rc = compte("RESPONSABLE_COLLECTE", "Collecte", "Rc");
        Compte chef = compte("CHEF_EQUIPE", "Gharbi", "Sami");
        Compte rp = compte("RESPONSABLE_PRESSOIR", "Pressoir", "Un");
        Compte autreRp = compte("RESPONSABLE_PRESSOIR", "Pressoir", "Deux");
        String pressoir = pressoirService.creerPressoir("Pressoir RP-" + System.nanoTime(), "Sfax", "1 rue", 2000.0, rp.id()).getId();
        String autrePressoir = pressoirService.creerPressoir("Autre RP-" + System.nanoTime(), "Sfax", "2 rue", 2000.0, autreRp.id()).getId();
        String vergerA = verger(agriA, "Verger A-" + System.nanoTime());
        String demandeA = demandeValidee(agriA, rc, vergerA, 300.0);
        String demandeB = demandeValidee(agriB, rc, verger(agriB, "Verger B-" + System.nanoTime()), 200.0);
        LocalDate demain = LocalDate.now().plusDays(1);
        String tournee = planifier(rc, chef, List.of(demandeA, demandeB), pressoir, demain);

        // RP08 seen by the responsable collecte: 500 kg announced on that day out of 2000.
        Map<String, Object> capacite = capaciteDe(rc, pressoir, demain);
        assertEquals(500.0, capacite.get("chargeAttendue"));
        assertEquals(1500.0, capacite.get("disponible"));
        assertTrue(notificationService.listerPourUtilisateur(rp.id()).stream().anyMatch(n -> n.getTitre().equals("Livraison prévue")));

        // RP02: the delivery is announced to its pressoir only, with its vergers and owners.
        Map<String, Object> livraison = livraison(rp, tournee);
        assertNotNull(livraison);
        assertEquals(false, livraison.get("receptionnable"));
        assertEquals("Sami Gharbi", livraison.get("chefEquipeNom"));
        List<Map<String, Object>> collectes = liste(livraison.get("collectes"));
        assertEquals(2, collectes.size());
        assertTrue(collectes.stream().anyMatch(c -> "Mouna Trabelsi".equals(c.get("agriculteurNom")) && vergerA.equals(c.get("vergerId"))));
        assertNull(livraison(autreRp, tournee));

        // RP03: nothing to receive before the tournée starts, nor from another pressoir, nor an unknown tournée.
        Map<String, Object> requete = new HashMap<>(Map.of("pressoirId", pressoir, "tourneeId", tournee, "qualiteGlobale", "BONNE",
                "tauxOlivesAbimees", 3.0, "tauxImpuretes", 1.0,
                "pesees", List.of(pesee(demandeA, 320.0, 290.0), pesee(demandeB, 210.0, 195.0))));
        confirmer(rp, requete).andExpect(status().isConflict());
        mockMvc.perform(post("/api/tournees/" + tournee + "/demarrer").header("Authorization", bearer(chef))).andExpect(status().isOk());
        assertEquals(true, livraison(rp, tournee).get("receptionnable"));
        Map<String, Object> ailleurs = new HashMap<>(requete);
        ailleurs.put("pressoirId", autrePressoir);
        confirmer(autreRp, ailleurs).andExpect(status().isConflict());
        Map<String, Object> inconnue = new HashMap<>(requete);
        inconnue.put("tourneeId", "tournee-inexistante");
        confirmer(rp, inconnue).andExpect(status().isNotFound());

        // RP05/RP06: net above gross and rates above 100 % are refused.
        Map<String, Object> netTropLourd = new HashMap<>(requete);
        netTropLourd.put("pesees", List.of(pesee(demandeA, 320.0, 330.0)));
        confirmer(rp, netTropLourd).andExpect(status().isBadRequest());
        Map<String, Object> taux = new HashMap<>(requete);
        taux.put("tauxImpuretes", 150.0);
        confirmer(rp, taux).andExpect(status().isBadRequest());

        // RP03/RP04/RP05: one weighing per verger, the totals are their sums.
        String reception = idDe(confirmer(rp, requete).andExpect(status().isCreated())
                .andExpect(jsonPath("$.poidsBrut").value(530.0))
                .andExpect(jsonPath("$.poidsNet").value(485.0))
                .andExpect(jsonPath("$.quantiteAnnoncee").value(500.0))
                .andExpect(jsonPath("$.pesees[0].demandeId").value(demandeA)));
        mockMvc.perform(post("/api/receptions/" + reception + "/pesees").header("Authorization", bearer(rp)).contentType("application/json")
                        .content(json(Map.of("poidsBrut", 10.0, "poidsNet", 9.0, "demandeId", "demande-d-une-autre-tournee"))))
                .andExpect(status().isBadRequest());
        assertNull(livraison(rp, tournee), "a received tournée leaves the expected deliveries");

        // RP07: the history says which vergers, whose, and what each one weighed.
        List<Map<String, Object>> historique = lire(mockMvc.perform(get("/api/receptions/moi/historique")
                .param("debut", LocalDate.now().toString()).param("fin", LocalDate.now().toString())
                .header("Authorization", bearer(rp))).andExpect(status().isOk()));
        Map<String, Object> ligne = historique.stream().filter(r -> reception.equals(r.get("id"))).findFirst().orElseThrow();
        assertEquals(demain.toString(), ligne.get("datePrevue"));
        assertTrue(liste(ligne.get("collectes")).stream()
                .anyMatch(c -> "Mouna Trabelsi".equals(c.get("agriculteurNom")) && Double.valueOf(290.0).equals(c.get("poidsNet"))));

        // Everyone concerned is told: the agriculteur with their own verger's weight.
        assertTrue(notificationService.listerPourUtilisateur(agriA.id()).stream()
                .anyMatch(n -> n.getTitre().equals("Réception confirmée au pressoir") && n.getMessage().contains("290 kg nets")));
        assertTrue(notificationService.listerPourUtilisateur(rc.id()).stream()
                .anyMatch(n -> n.getTitre().equals("Livraison réceptionnée") && n.getMessage().contains("485 kg nets")));

        // RP06: a refusal keeps its reason.
        mockMvc.perform(post("/api/receptions/" + reception + "/refuser").header("Authorization", bearer(rp))
                        .contentType("application/json").content(json(Map.of("motif", "Olives fermentées"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statutReception").value("REFUSEE"))
                .andExpect(jsonPath("$.motifRefus").value("Olives fermentées"));
        assertTrue(notificationService.listerPourUtilisateur(rc.id()).stream()
                .anyMatch(n -> n.getTitre().equals("Livraison refusée") && n.getMessage().contains("Olives fermentées")));
    }

    @Test
    void rp08_rp09_capacityIsCommunicatedAndAClosedPressoirCannotBeChosen() throws Exception {
        Compte agri = compte("AGRICULTEUR", "Trabelsi", "Mouna");
        Compte rc = compte("RESPONSABLE_COLLECTE", "Collecte", "Rc");
        Compte chef = compte("CHEF_EQUIPE", "Gharbi", "Sami");
        Compte rp = compte("RESPONSABLE_PRESSOIR", "Pressoir", "Cap");
        String pressoir = pressoirService.creerPressoir("Pressoir Cap-" + System.nanoTime(), "Sfax", "1 rue", 1000.0, rp.id()).getId();
        LocalDate jour = LocalDate.now().plusDays(2);
        planifier(rc, chef, List.of(demandeValidee(agri, rc, verger(agri, "V1-" + System.nanoTime()), 600.0)), pressoir, jour);
        assertEquals(400.0, capaciteDe(rc, pressoir, jour).get("disponible"));

        // Over capacity is allowed, but the pressoir is warned.
        planifier(rc, chef, List.of(demandeValidee(agri, rc, verger(agri, "V2-" + System.nanoTime()), 500.0)), pressoir, jour);
        Map<String, Object> plein = capaciteDe(rc, pressoir, jour);
        assertEquals(0.0, plein.get("disponible"));
        assertEquals(110.0, plein.get("tauxOccupation"));
        assertTrue(notificationService.listerPourUtilisateur(rp.id()).stream().anyMatch(n -> n.getMessage().contains("dépasse de 100 kg")));

        // RP08 for the pressoir: its load day by day.
        List<Map<String, Object>> previsions = lire(mockMvc.perform(get("/api/pressoirs/moi/previsions").param("jours", "7")
                .header("Authorization", bearer(rp))).andExpect(status().isOk()));
        assertEquals(7, previsions.size());
        assertEquals(1100.0, previsions.get(2).get("chargeAttendue"));

        // RP09: closing the pressoir is told to the responsables collecte with the tournées to redirect.
        mockMvc.perform(put("/api/pressoirs/" + pressoir + "/capacite").header("Authorization", bearer(rp)).contentType("application/json")
                        .content(json(Map.of("nouvelleCapaciteTotale", 1000.0, "nouveauStatut", "INDISPONIBLE", "commentaire", "Panne du broyeur"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.commentaireCapacite").value("Panne du broyeur"));
        assertTrue(notificationService.listerPourUtilisateur(rc.id()).stream()
                .anyMatch(n -> n.getTitre().equals("Capacité du pressoir mise à jour")
                        && n.getMessage().contains("2 tournée(s)") && n.getMessage().contains("Panne du broyeur")));
        assertEquals(true, capaciteDe(rc, pressoir, jour).get("ferme"));
        mockMvc.perform(post("/api/tournees").header("Authorization", bearer(rc)).contentType("application/json")
                        .content(json(Map.of("chefEquipeId", chef.id(), "datePrevue", jour.toString(), "pressoirId", pressoir,
                                "demandeIds", List.of(demandeValidee(agri, rc, verger(agri, "V3-" + System.nanoTime()), 100.0))))))
                .andExpect(status().isConflict());
    }

    @Test
    void rp10_performanceOverAPeriod() throws Exception {
        Compte rp = compte("RESPONSABLE_PRESSOIR", "Pressoir", "Perf");
        Pressoir pressoir = pressoirService.creerPressoir("Pressoir Perf-" + System.nanoTime(), "Sfax", "1 rue", 1000.0, rp.id());
        receptionService.confirmerReception(pressoir.getId(), tourneeTerminee(100.0), rp.id(), 100.0, 90.0,
                QualiteOlives.BONNE, 2.0, 1.0, 40.0, null);
        receptionService.confirmerReception(pressoir.getId(), tourneeTerminee(200.0), rp.id(), 200.0, 180.0,
                QualiteOlives.MOYENNE, 4.0, 3.0, 60.0, null);
        Reception refusee = receptionService.confirmerReception(pressoir.getId(), tourneeTerminee(50.0), rp.id(), 50.0, 45.0,
                QualiteOlives.INSUFFISANTE, 30.0, 10.0, 20.0, null);
        receptionService.refuser(refusee.getId(), rp.id(), "Trop d'impuretés");

        String aujourdhui = LocalDate.now().toString();
        mockMvc.perform(get("/api/receptions/moi/performances").param("debut", aujourdhui).param("fin", aujourdhui)
                        .header("Authorization", bearer(rp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombreReceptions").value(2))
                .andExpect(jsonPath("$.nombreRefusees").value(1))
                .andExpect(jsonPath("$.tauxRefus").value(33.3))
                .andExpect(jsonPath("$.quantiteNette").value(270.0))
                .andExpect(jsonPath("$.tauxTare").value(10.0))
                .andExpect(jsonPath("$.ecartAnnonce").value(-10.0))
                .andExpect(jsonPath("$.maturiteMoyenne").value(50.0))
                .andExpect(jsonPath("$.kgParQualite.BONNE").value(90.0))
                .andExpect(jsonPath("$.kgParQualite.MOYENNE").value(180.0))
                .andExpect(jsonPath("$.tauxOccupation").value(27.0))
                .andExpect(jsonPath("$.parJour.length()").value(1));
        mockMvc.perform(get("/api/receptions/moi/performances").param("debut", aujourdhui)
                        .param("fin", LocalDate.now().minusDays(1).toString()).header("Authorization", bearer(rp)))
                .andExpect(status().isBadRequest());
    }

    private String tourneeTerminee(double quantite) {
        Tournee tournee = new Tournee();
        tournee.setStatutTournee(StatutTournee.TERMINEE);
        tournee.setDatePrevue(LocalDate.now());
        tournee.setQuantiteTotale(quantite);
        return tourneeRepository.save(tournee).getId();
    }

    private ResultActions confirmer(Compte rp, Map<String, Object> requete) throws Exception {
        return mockMvc.perform(post("/api/receptions").header("Authorization", bearer(rp)).contentType("application/json").content(json(requete)));
    }

    private static Map<String, Object> pesee(String demandeId, double brut, double net) {
        return Map.of("demandeId", demandeId, "poidsBrut", brut, "poidsNet", net);
    }

    private Map<String, Object> livraison(Compte rp, String tournee) throws Exception {
        return lire(mockMvc.perform(get("/api/receptions/moi/livraisons").header("Authorization", bearer(rp))).andExpect(status().isOk()))
                .stream().filter(l -> tournee.equals(l.get("tourneeId"))).findFirst().orElse(null);
    }

    private Map<String, Object> capaciteDe(Compte rc, String pressoirId, LocalDate date) throws Exception {
        Map<String, Object> ligne = lire(mockMvc.perform(get("/api/pressoirs/capacites").param("date", date.toString())
                        .header("Authorization", bearer(rc))).andExpect(status().isOk()))
                .stream().filter(c -> pressoirId.equals(((Map<?, ?>) c.get("pressoir")).get("id"))).findFirst().orElseThrow();
        @SuppressWarnings("unchecked")
        Map<String, Object> jour = (Map<String, Object>) ligne.get("jour");
        return jour;
    }

    private List<Map<String, Object>> lire(ResultActions resultat) throws Exception {
        return objectMapper.readValue(resultat.andReturn().getResponse().getContentAsString(), new TypeReference<>() {
        });
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> liste(Object valeur) {
        return (List<Map<String, Object>>) valeur;
    }

    private Compte compte(String role, String nom, String prenom) throws Exception {
        long n = System.nanoTime();
        String email = role.toLowerCase() + "-" + n + "@example.com";
        String motDePasse = "motdepasse123";
        String id = switch (role) {
            case "AGRICULTEUR" -> compteService.creerAgriculteur(nom, prenom, email, "20000000", motDePasse, null, "Sfax").getId();
            case "CHEF_EQUIPE" -> compteService.creerChefEquipe(nom, prenom, email, "20000000", motDePasse, "CHEF-" + n).getId();
            case "RESPONSABLE_COLLECTE" -> compteService.creerResponsableCollecte(nom, prenom, email, "20000000", motDePasse).getId();
            case "RESPONSABLE_PRESSOIR" -> compteService.creerResponsablePressoir(nom, prenom, email, "20000000", motDePasse).getId();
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

    private String planifier(Compte rc, Compte chef, List<String> demandes, String pressoirId, LocalDate date) throws Exception {
        return idDe(mockMvc.perform(post("/api/tournees").header("Authorization", bearer(rc)).contentType("application/json")
                        .content(json(Map.of("chefEquipeId", chef.id(), "datePrevue", date.toString(),
                                "demandeIds", demandes, "pressoirId", pressoirId))))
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
