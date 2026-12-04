package com.oliveconnect.controller.utilisateurs;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** The applicant confirms their registration email by typing back the 6-digit code it received. */
public record VerificationEmailRequest(
        @NotBlank @Email String email,
        @NotBlank @Pattern(regexp = "[0-9]{6}", message = "doit contenir exactement 6 chiffres") String code) {
}
