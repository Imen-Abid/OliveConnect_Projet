package com.oliveconnect.controller.pressoirs;

import com.oliveconnect.entity.pressoirs.Pesee;

import java.time.LocalDateTime;

/** demandeId: the verger this weighing belongs to (RP04), null for a whole benne. */
public record PeseeReponse(String id, Double poidsBrut, Double poidsNet, LocalDateTime datePesee, String demandeId) {

    public static PeseeReponse depuis(Pesee pesee) {
        return new PeseeReponse(pesee.getId(), pesee.getPoidsBrut(), pesee.getPoidsNet(), pesee.getDatePesee(), pesee.getDemandeId());
    }
}
