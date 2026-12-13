package com.oliveconnect;

import com.oliveconnect.entity.enums.StatutDemande;
import com.oliveconnect.entity.enums.StatutIncident;
import com.oliveconnect.entity.enums.StatutRessource;
import com.oliveconnect.entity.enums.StatutTournee;
import com.oliveconnect.entity.enums.StatutVerger;
import com.oliveconnect.entity.enums.TypeRecolte;
import com.oliveconnect.entity.planification.Affectation;
import com.oliveconnect.entity.planification.Incident;
import com.oliveconnect.entity.planification.Tournee;
import com.oliveconnect.entity.planification.Tracteur;
import com.oliveconnect.entity.vergers.DemandeRecolte;
import com.oliveconnect.entity.vergers.Verger;
import com.oliveconnect.exception.AccesRefuseException;
import com.oliveconnect.exception.ConflitMetierException;
import com.oliveconnect.repository.planification.TracteurRepository;
import com.oliveconnect.repository.vergers.DemandeRecolteRepository;
import com.oliveconnect.repository.vergers.VergerRepository;
import com.oliveconnect.service.planification.AffectationService;
import com.oliveconnect.service.planification.IncidentService;
import com.oliveconnect.service.planification.RessourceService;
import com.oliveconnect.service.planification.TourneeService;
import com.oliveconnect.service.utilisateurs.CompteService;
import com.oliveconnect.service.vergers.DemandeRecolteService;
import com.oliveconnect.service.vergers.VergerService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Permanent regression coverage for steps 13-14's business logic, including
 * the N+1 query fix (planifierTournee/changerStatutVergersGroupes now use
 * findAllById) -- this test doesn't change behaviour vs. before that fix,
 * which is exactly the point: the fix changed HOW the data is fetched, not
 * WHAT the workflow does. Needs a real replica-set-backed MongoDB
 * (@Transactional: planifierTournee, annulerDemande, affecter/liberer).
 */
@SpringBootTest
class PlanificationWorkflowTest {

    @Autowired private VergerService vergerService;
    @Autowired private DemandeRecolteService demandeRecolteService;
    @Autowired private TourneeService tourneeService;
    @Autowired private RessourceService ressourceService;
    @Autowired private AffectationService affectationService;
    @Autowired private IncidentService incidentService;
    @Autowired private VergerRepository vergerRepository;
    @Autowired private DemandeRecolteRepository demandeRecolteRepository;
    @Autowired private TracteurRepository tracteurRepository;
    @Autowired private CompteService compteService;

    /** planifierTournee now requires a real, active chef d'équipe account (no more made-up ids). */
    private String creerChefEquipe() {
        long n = System.nanoTime();
        return compteService.creerChefEquipe("Chef", "Test", "chef-" + n + "@example.com", "20000000",
                "motdepasse123", "CHEF-" + n).getId();
    }

    @Test
    void ownershipIsEnforced() {
        Verger verger = vergerService.declarerVerger("agri-own-" + System.nanoTime(), "Verger Ownership",
                new GeoJsonPoint(10.76, 34.74), 5.0, 1000.0);

        AccesRefuseException ex = assertThrows(AccesRefuseException.class, () ->
                demandeRecolteService.declarerRecolte("quelqu-un-d-autre", verger.getId(), LocalDate.now().plusDays(3),
                        500.0, TypeRecolte.PLANIFIEE, "pas mon verger"));
        assertTrue(ex.getMessage().contains("n'appartient pas"));
    }

    @Test
    void fullWorkflowEndToEnd() {
        String agriId = "agri-flow-" + System.nanoTime();
        Verger verger = vergerService.declarerVerger(agriId, "Verger Flow",
                new GeoJsonPoint(10.76, 34.74), 5.0, 1000.0);
        DemandeRecolte demande = demandeRecolteService.declarerRecolte(agriId, verger.getId(),
                LocalDate.now().plusDays(2), 800.0, TypeRecolte.PLANIFIEE, "test flow");
        demandeRecolteService.valider(demande.getId(), "rc-flow");

        // Planifier -- transactional demande<->tournee consistency, via findAllById now.
        Tournee tournee = tourneeService.planifierTournee(creerChefEquipe(), LocalDate.now().plusDays(2), List.of(demande.getId()));
        assertEquals(StatutTournee.PLANIFIEE, tournee.getStatutTournee());
        assertEquals(800.0, tournee.getQuantiteTotale());
        DemandeRecolte demandeRechargee = demandeRecolteRepository.findById(demande.getId()).orElseThrow();
        assertEquals(tournee.getId(), demandeRechargee.getTourneeId());

        // Affecter un tracteur -- transactional Affectation<->Ressource.statutRessource.
        // Unique plate: "% 1000" gave only 1000 values, which collided with plates left by earlier runs.
        Tracteur tracteur = ressourceService.creerTracteur("TR-FLOW-" + System.nanoTime(), "123 TN " + System.nanoTime());
        Affectation affectation = affectationService.affecter(tournee.getId(), tracteur.getId(), LocalDate.now().plusDays(2), 800.0);
        assertEquals(StatutRessource.RESERVEE, tracteurRepository.findById(tracteur.getId()).orElseThrow().getStatutRessource());

        // A second affectation attempt on the same tracteur must fail -- no double-booking.
        ConflitMetierException doubleBooking = assertThrows(ConflitMetierException.class, () ->
                affectationService.affecter(tournee.getId(), tracteur.getId(), LocalDate.now().plusDays(2), 100.0));
        assertTrue(doubleBooking.getMessage().contains("disponible"));

        // Demarrer -- the vergers move to EN_COURS_RECOLTE one by one, when the
        // chef starts on each (CE08), not when the tournée starts.
        StatutVerger avant = vergerRepository.findById(verger.getId()).orElseThrow().getStatutVerger();
        tourneeService.demarrerTournee(tournee.getId(), tournee.getChefEquipeId());
        assertEquals(avant, vergerRepository.findById(verger.getId()).orElseThrow().getStatutVerger());

        // Signaler + resoudre un incident.
        Incident incident = incidentService.signaler(tournee.getId(), tournee.getChefEquipeId(), "Panne mineure", "FAIBLE");
        assertEquals(StatutIncident.OUVERT, incident.getStatutIncident());
        assertEquals(StatutIncident.RESOLU, incidentService.resoudre(incident.getId()).getStatutIncident());

        // Enregistrer la quantite reelle, puis cloturer -- verger status propagates again.
        tourneeService.enregistrerQuantiteRecoltee(tournee.getId(), tournee.getChefEquipeId(), 750.0);
        tourneeService.cloturerTournee(tournee.getId(), tournee.getChefEquipeId());
        assertEquals(StatutVerger.RECOLTE_TERMINEE, vergerRepository.findById(verger.getId()).orElseThrow().getStatutVerger());

        // Liberer -- back to DISPONIBLE.
        affectationService.liberer(affectation.getIdAffectation());
        assertEquals(StatutRessource.DISPONIBLE, tracteurRepository.findById(tracteur.getId()).orElseThrow().getStatutRessource());
    }

    @Test
    void annulerDemandeAtomicallyRemovesItFromTourneeDemandeIds() {
        String agriId = "agri-cancel-" + System.nanoTime();
        Verger verger = vergerService.declarerVerger(agriId, "Verger Cancel",
                new GeoJsonPoint(10.76, 34.74), 5.0, 1000.0);
        DemandeRecolte demande = demandeRecolteService.declarerRecolte(agriId, verger.getId(),
                LocalDate.now().plusDays(3), 500.0, TypeRecolte.PLANIFIEE, "test");
        demandeRecolteService.valider(demande.getId(), "rc-1");

        Tournee tournee = tourneeService.planifierTournee(creerChefEquipe(), LocalDate.now().plusDays(3), List.of(demande.getId()));
        assertTrue(tournee.getDemandeIds().contains(demande.getId()));

        demandeRecolteService.annulerDemande(demande.getId(), agriId);

        Tournee rechargee = tourneeService.consulterDetails(tournee.getId());
        assertFalse(rechargee.getDemandeIds().contains(demande.getId()),
                "the cancelled demande must be atomically removed from Tournee.demandeIds");
        assertEquals(StatutDemande.ANNULEE, demandeRecolteRepository.findById(demande.getId()).orElseThrow().getStatutRecolte());
    }
}
