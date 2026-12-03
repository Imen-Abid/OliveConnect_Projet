package com.oliveconnect.service.pressoirs;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Plain result shape for ReceptionService#consulterPerformances -- not an
 * entity, just what the MongoDB aggregation pipeline produces. Will likely
 * get wrapped by a proper response DTO once the Controller layer exists.
 */
@Getter
@Setter
@NoArgsConstructor
public class PerformancePressoir {

    private String pressoirId;
    private Long nombreReceptions;
    private Double quantiteTotale;
    private Double qualiteMoyenne;
}
