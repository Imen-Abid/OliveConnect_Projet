package com.oliveconnect.controller.utilisateurs;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record RenvoiCodeRequest(@NotBlank @Email String email) {
}
