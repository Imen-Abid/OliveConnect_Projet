package com.oliveconnect.controller.externe;

import com.oliveconnect.entity.enums.StatutService;
import com.oliveconnect.service.externe.SourceExterneService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * AD05 "gérer les référentiels" + AD08 "superviser le serveur" -- read-only
 * on purpose: every source here (ServiceMeteo/CapteurMaturite/
 * SystemePressoir) is provisioned once at startup by SourceExterneSeeder
 * (step 16), not through the API, so there's no POST/PUT here to expose --
 * only the Administrateur's oversight view of what's configured. Class-level
 * @PreAuthorize since all three read endpoints need it.
 */
@RestController
@RequestMapping("/api/sources-externes")
@PreAuthorize("hasRole('ADMINISTRATEUR')")
public class SourceExterneController {

    private final SourceExterneService sourceExterneService;

    public SourceExterneController(SourceExterneService sourceExterneService) {
        this.sourceExterneService = sourceExterneService;
    }

    @GetMapping("/meteo")
    public List<ServiceMeteoReponse> listerServicesMeteo(@RequestParam(required = false) StatutService statut) {
        return sourceExterneService.listerServicesMeteo(statut).stream().map(ServiceMeteoReponse::depuis).toList();
    }

    @GetMapping("/capteurs")
    public List<CapteurMaturiteReponse> listerCapteurs() {
        return sourceExterneService.listerCapteurs().stream().map(CapteurMaturiteReponse::depuis).toList();
    }

    @GetMapping("/systemes-pressoir")
    public List<SystemePressoirReponse> listerSystemesPressoir() {
        return sourceExterneService.listerSystemesPressoir().stream().map(SystemePressoirReponse::depuis).toList();
    }
}
