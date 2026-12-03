package com.oliveconnect.service.pressoirs;

import com.oliveconnect.entity.enums.StatutPressoir;
import com.oliveconnect.entity.pressoirs.Pressoir;
import com.oliveconnect.exception.AccesRefuseException;
import com.oliveconnect.exception.ConflitMetierException;
import com.oliveconnect.exception.RessourceIntrouvableException;
import com.oliveconnect.repository.pressoirs.PressoirRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class PressoirService {

    private final PressoirRepository pressoirRepository;

    public PressoirService(PressoirRepository pressoirRepository) {
        this.pressoirRepository = pressoirRepository;
    }

    /**
     * AD05 "Gérer les référentiels" -- pressoirs are reference data set up
     * by an Administrateur. Pre-checks the 1-1 responsableId constraint
     * (same reasoning as CompteService's email pre-check in step 12: the
     * unique index would catch it anyway, but a clear error here beats a
     * raw DuplicateKeyException for a relationship this central).
     */
    public Pressoir creerPressoir(String nom, String location, String adresse, Double capaciteTotale, String responsableId) {
        if (pressoirRepository.findByResponsableId(responsableId).isPresent()) {
            throw new ConflitMetierException("Ce responsable gère déjà un pressoir: " + responsableId);
        }
        Pressoir pressoir = new Pressoir();
        pressoir.setNom(nom);
        pressoir.setLocation(location);
        pressoir.setAdresse(adresse);
        pressoir.setCapaciteTotale(capaciteTotale);
        pressoir.setStatutPressoir(StatutPressoir.DISPONIBLE);
        pressoir.setResponsableId(responsableId);
        return pressoirRepository.save(pressoir);
    }

    /** RP01 "Accéder à l'espace du pressoir". */
    public Optional<Pressoir> trouverParResponsable(String responsableId) {
        return pressoirRepository.findByResponsableId(responsableId);
    }

    /** Which pressoirs currently have capacity -- checked when a ResponsableCollecte plans a tournee. */
    public List<Pressoir> listerParStatut(StatutPressoir statut) {
        return pressoirRepository.findByStatutPressoir(statut);
    }

    /** RP08/RP09 "Communiquer/Mettre à jour la capacité disponible" (diagram: actualiserCapacite()). */
    public Pressoir actualiserCapacite(String id, String responsableId, Double nouvelleCapaciteTotale, StatutPressoir nouveauStatut) {
        Pressoir pressoir = trouverOuEchouer(id);
        exigerResponsable(pressoir, responsableId);
        pressoir.setCapaciteTotale(nouvelleCapaciteTotale);
        pressoir.setStatutPressoir(nouveauStatut);
        return pressoirRepository.save(pressoir);
    }

    /** Package-private: used by ReceptionService to validate pressoir ownership without duplicating the lookup. */
    Pressoir trouverOuEchouer(String id) {
        return pressoirRepository.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Pressoir introuvable: " + id));
    }

    private void exigerResponsable(Pressoir pressoir, String responsableId) {
        if (!pressoir.getResponsableId().equals(responsableId)) {
            throw new AccesRefuseException("Ce pressoir n'est pas géré par ce responsable.");
        }
    }
}
