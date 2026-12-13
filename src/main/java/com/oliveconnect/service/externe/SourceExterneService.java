package com.oliveconnect.service.externe;

import com.oliveconnect.entity.enums.StatutService;
import com.oliveconnect.entity.externe.CapteurMaturite;
import com.oliveconnect.entity.externe.ServiceMeteo;
import com.oliveconnect.entity.externe.SystemePressoir;
import com.oliveconnect.repository.externe.CapteurMaturiteRepository;
import com.oliveconnect.repository.externe.ServiceMeteoRepository;
import com.oliveconnect.repository.externe.SystemePressoirRepository;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * AD05 "Gérer les référentiels" -- registering/configuring the simulated
 * external sources. Same one-service-per-hierarchy pattern as CompteService
 * (step 12) and RessourceService (step 14).
 */
@Service
public class SourceExterneService {

    private final ServiceMeteoRepository serviceMeteoRepository;
    private final CapteurMaturiteRepository capteurMaturiteRepository;
    private final SystemePressoirRepository systemePressoirRepository;

    public SourceExterneService(ServiceMeteoRepository serviceMeteoRepository,
                                 CapteurMaturiteRepository capteurMaturiteRepository,
                                 SystemePressoirRepository systemePressoirRepository) {
        this.serviceMeteoRepository = serviceMeteoRepository;
        this.capteurMaturiteRepository = capteurMaturiteRepository;
        this.systemePressoirRepository = systemePressoirRepository;
    }

    /** Idempotent, same pattern as RoleService.creerSiAbsent (step 12) -- used by SourceExterneSeeder at startup. */
    public ServiceMeteo creerServiceMeteoSiAbsent(String nom, String urlAPI, String cleAPI) {
        return serviceMeteoRepository.findByNom(nom).orElseGet(() -> {
            ServiceMeteo source = new ServiceMeteo();
            source.setNom(nom);
            source.setType("METEO");
            source.setFormat("JSON");
            source.setUrlAPI(urlAPI);
            source.setCleAPI(cleAPI);
            source.setStatut(StatutService.ACTIF);
            return serviceMeteoRepository.save(source);
        });
    }

    public CapteurMaturite creerCapteurSiAbsent(String nom, String localisation) {
        return capteurMaturiteRepository.findByNom(nom).orElseGet(() -> {
            CapteurMaturite capteur = new CapteurMaturite();
            capteur.setNom(nom);
            capteur.setType("CAPTEUR_MATURITE");
            capteur.setFormat("JSON");
            capteur.setLocalisation(localisation);
            return capteurMaturiteRepository.save(capteur);
        });
    }

    public SystemePressoir creerSystemePressoirSiAbsent(String nom, String adresse) {
        return systemePressoirRepository.findByNom(nom).orElseGet(() -> {
            SystemePressoir systeme = new SystemePressoir();
            systeme.setNom(nom);
            systeme.setType("SYSTEME_PRESSOIR");
            systeme.setFormat("JSON");
            systeme.setAdresse(adresse);
            return systemePressoirRepository.save(systeme);
        });
    }

    /** AD08 "Superviser le serveur": every configured weather source, optionally narrowed to one status. */
    public List<ServiceMeteo> listerServicesMeteo(StatutService statut) {
        return statut != null ? serviceMeteoRepository.findByStatut(statut) : serviceMeteoRepository.findAllServicesMeteo();
    }

    public List<CapteurMaturite> listerCapteurs() {
        return capteurMaturiteRepository.findAllCapteurs();
    }

    public List<SystemePressoir> listerSystemesPressoir() {
        return systemePressoirRepository.findAllSystemesPressoir();
    }
}
