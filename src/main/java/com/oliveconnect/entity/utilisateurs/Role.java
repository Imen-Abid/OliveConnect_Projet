package com.oliveconnect.entity.utilisateurs;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * One of the six fixed system roles (AGRICULTEUR, RESPONSABLE_COLLECTE, ...).
 * Seeded once at startup; not created through the API.
 */
@Document(collection = "roles")
@Getter
@Setter
@NoArgsConstructor
public class Role {

    @Id
    private String id;

    private String nom;

    private String description;
}
