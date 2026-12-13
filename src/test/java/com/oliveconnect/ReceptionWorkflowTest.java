package com.oliveconnect;

import com.oliveconnect.entity.enums.QualiteOlives;
import com.oliveconnect.entity.enums.StatutReception;
import com.oliveconnect.entity.enums.StatutTournee;
import com.oliveconnect.entity.planification.Tournee;
import com.oliveconnect.entity.pressoirs.Pressoir;
import com.oliveconnect.entity.pressoirs.Reception;
import com.oliveconnect.exception.AccesRefuseException;
import com.oliveconnect.exception.ConflitMetierException;
import com.oliveconnect.repository.planification.TourneeRepository;
import com.oliveconnect.repository.pressoirs.ReceptionRepository;
import com.oliveconnect.service.pressoirs.PerformancePressoir;
import com.oliveconnect.service.pressoirs.PressoirService;
import com.oliveconnect.service.pressoirs.ReceptionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.OptimisticLockingFailureException;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Permanent regression coverage for steps 15-16's reception/pressoir
 * business logic, plus the @Version fix on Reception added after a review
 * (ajouterPesee's read-modify-write race on the embedded pesees list, see
 * Reception.version's javadoc). The locking test below proves that fix
 * actually works, instead of just trusting the annotation is present.
 */
@SpringBootTest
class ReceptionWorkflowTest {

    @Autowired private PressoirService pressoirService;
    @Autowired private ReceptionService receptionService;
    @Autowired private TourneeRepository tourneeRepository;
    @Autowired private ReceptionRepository receptionRepository;

    @Test
    void confirmerReceptionThenAjouterPeseeAccumulatesTotalsAndEnforcesOwnership() {
        String responsableId = "resp-recep-" + System.nanoTime();
        Pressoir pressoir = pressoirService.creerPressoir("Pressoir Recep", "Sfax", "1 rue Test", 5000.0, responsableId);
        Tournee brouillon = tourneeRepository.save(new Tournee());
        brouillon.setStatutTournee(StatutTournee.EN_COURS);
        Tournee tournee = tourneeRepository.save(brouillon);

        Reception reception = receptionService.confirmerReception(pressoir.getId(), tournee.getId(), responsableId,
                100.0, 95.0, QualiteOlives.BONNE, 2.0, 1.0, 50.0, "ok");
        assertEquals(StatutReception.CONFIRMEE, reception.getStatutReception());

        // A second confirmation for the same tournee must be rejected.
        assertThrows(ConflitMetierException.class, () ->
                receptionService.confirmerReception(pressoir.getId(), tournee.getId(), responsableId,
                        50.0, 48.0, QualiteOlives.BONNE, 1.0, 1.0, 50.0, "doublon"));

        // Running totals accumulate across weighings, not just reflect the latest one.
        Reception apresPesee = receptionService.ajouterPesee(reception.getId(), responsableId, 20.0, 19.0);
        assertEquals(120.0, apresPesee.getPoidsBrut());
        assertEquals(114.0, apresPesee.getPoidsNet());
        assertEquals(2, apresPesee.getPesees().size());

        // ajouterPesee also enforces ownership now (step 21) -- another responsable can't add a weighing to this reception.
        assertThrows(AccesRefuseException.class, () -> receptionService.ajouterPesee(reception.getId(), "un-autre-responsable", 1.0, 1.0));

        // Ownership is enforced on quality-correction and refusal, same pattern as the planification layer.
        AccesRefuseException ex = assertThrows(AccesRefuseException.class, () ->
                receptionService.enregistrerQualite(reception.getId(), "un-autre-responsable", QualiteOlives.MOYENNE, 0.0, 0.0));
        assertTrue(ex.getMessage().contains("n'est pas gérée"));

        receptionService.refuser(reception.getId(), responsableId);
        assertEquals(StatutReception.REFUSEE, receptionRepository.findById(reception.getId()).orElseThrow().getStatutReception());
    }

    @Test
    void consulterPerformancesAggregatesOnlyConfirmedReceptionsForThatPressoir() {
        String responsableId = "resp-perf-" + System.nanoTime();
        Pressoir pressoir = pressoirService.creerPressoir("Pressoir Perf", "Sousse", "2 rue Test", 5000.0, responsableId);

        Tournee t1 = tourneeRepository.save(tourneeTerminee());
        receptionService.confirmerReception(pressoir.getId(), t1.getId(), responsableId,
                100.0, 90.0, QualiteOlives.BONNE, 1.0, 1.0, 40.0, "r1");
        Tournee t2 = tourneeRepository.save(tourneeTerminee());
        Reception r2 = receptionService.confirmerReception(pressoir.getId(), t2.getId(), responsableId,
                200.0, 180.0, QualiteOlives.BONNE, 0.5, 0.5, 60.0, "r2");
        receptionService.refuser(r2.getId(), responsableId); // must be excluded from the aggregation (not CONFIRMEE)

        PerformancePressoir performance = receptionService.consulterPerformances(pressoir.getId());
        assertEquals(1L, performance.getNombreReceptions());
        assertEquals(90.0, performance.getQuantiteTotale());
        assertEquals(40.0, performance.getQualiteMoyenne());
    }

    @Test
    void concurrentSavesOnTheSameReceptionAreRejectedByOptimisticLocking() {
        String responsableId = "resp-lock-" + System.nanoTime();
        Pressoir pressoir = pressoirService.creerPressoir("Pressoir Lock", "Sfax", "3 rue Test", 5000.0, responsableId);
        Tournee tournee = tourneeRepository.save(tourneeTerminee());
        Reception reception = receptionService.confirmerReception(pressoir.getId(), tournee.getId(), responsableId,
                100.0, 95.0, QualiteOlives.BONNE, 1.0, 1.0, 50.0, "lock-test");

        // Two independent in-memory copies of the SAME document version, simulating two
        // concurrent requests that both read before either writes.
        Reception copieA = receptionRepository.findById(reception.getId()).orElseThrow();
        Reception copieB = receptionRepository.findById(reception.getId()).orElseThrow();
        assertEquals(copieA.getVersion(), copieB.getVersion());

        copieA.setObservation("mise a jour par A");
        receptionRepository.save(copieA); // succeeds, version bumps from under copieB

        copieB.setObservation("mise a jour par B, sur une version maintenant obsolete");
        assertThrows(OptimisticLockingFailureException.class, () -> receptionRepository.save(copieB),
                "saving a stale version must fail instead of silently overwriting A's update (lost-update race)");
    }

    private static Tournee tourneeTerminee() {
        Tournee tournee = new Tournee();
        tournee.setStatutTournee(StatutTournee.TERMINEE);
        return tournee;
    }
}
