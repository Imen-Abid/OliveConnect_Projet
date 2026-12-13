package com.oliveconnect.controller.pressoirs;

import com.oliveconnect.service.pressoirs.CapacitePressoirService;

import java.time.LocalDate;

/** RP08: a pressoir's capacity on a given day (kg). tauxOccupation in %. */
public record CapaciteJourReponse(LocalDate date, double capacite, double chargeRecue, double chargeAttendue,
                                  double disponible, int livraisonsAttendues, boolean ferme, double tauxOccupation) {

    public static CapaciteJourReponse depuis(CapacitePressoirService.CapaciteJour j) {
        return new CapaciteJourReponse(j.date(), j.capacite(), j.chargeRecue(), j.chargeAttendue(), j.disponible(),
                j.livraisonsAttendues(), j.ferme(), j.tauxOccupation());
    }
}
