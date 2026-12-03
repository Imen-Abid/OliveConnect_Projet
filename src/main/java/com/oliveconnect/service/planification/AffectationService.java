package com.oliveconnect.service.planification;

import com.oliveconnect.entity.enums.StatutAffectation;
import com.oliveconnect.entity.enums.StatutRessource;
import com.oliveconnect.entity.planification.Affectation;
import com.oliveconnect.entity.planification.Ressource;
import com.oliveconnect.exception.ConflitMetierException;
import com.oliveconnect.exception.RessourceIntrouvableException;
import com.oliveconnect.repository.planification.AffectationRepository;
import com.oliveconnect.repository.planification.RessourceRepository;
import com.oliveconnect.repository.planification.TourneeRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/**
 * Backs RC12/RL08-RL10 "Affecter les ressources". affecter() and liberer()
 * are both transactional: each touches an Affectation document AND flips
 * the corresponding Ressource's statutRessource. If only one write landed,
 * either a resource stays RESERVEE with no Affectation to justify it, or --
 * worse -- it still reads DISPONIBLE while actually committed, letting a
 * second ResponsableLogistique double-book the same tracteur.
 */
@Slf4j
@Service
public class AffectationService {

    private final AffectationRepository affectationRepository;
    private final RessourceRepository ressourceRepository;
    private final TourneeRepository tourneeRepository;
    private final RessourceService ressourceService;

    public AffectationService(AffectationRepository affectationRepository, RessourceRepository ressourceRepository,
                              TourneeRepository tourneeRepository, RessourceService ressourceService) {
        this.affectationRepository = affectationRepository;
        this.ressourceRepository = ressourceRepository;
        this.tourneeRepository = tourneeRepository;
        this.ressourceService = ressourceService;
    }

    @Transactional
    public Affectation affecter(String tourneeId, String ressourceId, LocalDate dateAffectation, Double quantite) {
        tourneeRepository.findById(tourneeId)
                .orElseThrow(() -> new RessourceIntrouvableException("Tournée introuvable: " + tourneeId));
        Ressource ressource = ressourceRepository.findById(ressourceId)
                .orElseThrow(() -> new RessourceIntrouvableException("Ressource introuvable: " + ressourceId));
        if (ressource.getStatutRessource() != StatutRessource.DISPONIBLE) {
            throw new ConflitMetierException("Cette ressource n'est pas disponible: " + ressourceId);
        }

        Affectation affectation = new Affectation();
        affectation.setTourneeId(tourneeId);
        affectation.setRessourceId(ressourceId);
        affectation.setDateAffectation(dateAffectation);
        affectation.setQuantite(quantite);
        affectation.setStatutAffectation(StatutAffectation.PLANIFIEE);
        Affectation sauvegardee = affectationRepository.save(affectation);

        ressourceService.changerStatutRessource(ressourceId, StatutRessource.RESERVEE);
        log.info("Ressource {} affectée à la tournée {}", ressourceId, tourneeId);
        return sauvegardee;
    }

    @Transactional
    public Affectation liberer(String idAffectation) {
        Affectation affectation = affectationRepository.findById(idAffectation)
                .orElseThrow(() -> new RessourceIntrouvableException("Affectation introuvable: " + idAffectation));
        affectation.setStatutAffectation(StatutAffectation.TERMINEE);
        Affectation sauvegardee = affectationRepository.save(affectation);

        ressourceService.changerStatutRessource(affectation.getRessourceId(), StatutRessource.DISPONIBLE);
        log.info("Affectation {} libérée (ressource {} redevenue disponible)", idAffectation, affectation.getRessourceId());
        return sauvegardee;
    }

    /** CE03/RC10: resources assigned to a given tournee. */
    public List<Affectation> listerPourTournee(String tourneeId) {
        return affectationRepository.findByTourneeId(tourneeId);
    }

    public List<Affectation> listerPourRessource(String ressourceId) {
        return affectationRepository.findByRessourceId(ressourceId);
    }
}
