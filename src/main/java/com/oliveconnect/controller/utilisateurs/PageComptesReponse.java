package com.oliveconnect.controller.utilisateurs;

import java.util.List;

/** One page of the admin account list. A plain record rather than Spring's Page, whose JSON shape isn't stable across versions. */
public record PageComptesReponse(List<CompteReponse> contenu, int page, int taille, long total, int totalPages) {
}
