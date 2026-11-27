package com.oliveconnect.controller.pressoirs;

import com.oliveconnect.entity.pressoirs.Pesee;

import java.time.LocalDateTime;

public record PeseeReponse(String id, Double poidsBrut, Double poidsNet, LocalDateTime datePesee) {

    public static PeseeReponse depuis(Pesee pesee) {
        return new PeseeReponse(pesee.getId(), pesee.getPoidsBrut(), pesee.getPoidsNet(), pesee.getDatePesee());
    }
}
