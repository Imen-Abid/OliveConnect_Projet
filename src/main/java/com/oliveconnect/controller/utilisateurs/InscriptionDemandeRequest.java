package com.oliveconnect.controller.utilisateurs;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** V05/A01 "demander une inscription" -- a Visitor's self-service registration request, reviewed by an Administrateur before any account exists. */
public record InscriptionDemandeRequest(
        @NotBlank String nom,
        @NotBlank String prenom,
        @NotBlank @Email String email,
        @NotBlank String telephone,
        @NotBlank @Size(min = 8, message = "doit contenir au moins 8 caractères") String motDePasse,
        @NotBlank String adresse,
        String commentaire) {
}
