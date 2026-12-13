package com.oliveconnect.controller.planification;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** RC12: what the ResponsableCollecte asks the logistique for, e.g. "2 bennes de 3 t et 4 ouvriers". */
public record DemanderRessourcesRequest(@NotBlank @Size(max = 500) String message) {
}
