package com.oliveconnect.controller.pressoirs;

import com.oliveconnect.service.pressoirs.CapacitePressoirService;

/** RP08 as seen by the responsable collecte planning a tournée: a pressoir and what it can still take that day. */
public record CapacitePressoirReponse(PressoirReponse pressoir, CapaciteJourReponse jour) {

    public static CapacitePressoirReponse depuis(CapacitePressoirService.CapacitePressoir c) {
        return new CapacitePressoirReponse(PressoirReponse.depuis(c.pressoir()), CapaciteJourReponse.depuis(c.jour()));
    }
}
