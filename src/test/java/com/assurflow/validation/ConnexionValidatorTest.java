package com.assurflow.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class ConnexionValidatorTest {

    private final ConnexionValidator validator = new ConnexionValidator();

    @Test
    void lesDeuxChampsRenseignesSontValides() {
        assertTrue(validator.valider("jean@mail.fr", "x").isEmpty());
    }

    @Test
    void emailEtMotDePasseSontObligatoires() {
        var erreurs = validator.valider(null, null);

        assertEquals("L'e-mail est obligatoire.", erreurs.get("email"));
        assertEquals("Le mot de passe est obligatoire.", erreurs.get("motDePasse"));
        assertEquals(List.of("email", "motDePasse"), List.copyOf(erreurs.keySet()));
    }

    @Test
    void unEmailDeSeulsEspacesEstVideMaisUnMotDePasseDEspacesEstUneSaisie() {
        var erreurs = validator.valider("   ", "  ");

        assertEquals(List.of("email"), List.copyOf(erreurs.keySet()));
    }

    @Test
    void unMotDePasseVideEstRefuse() {
        assertEquals("Le mot de passe est obligatoire.", validator.valider("jean@mail.fr", "").get("motDePasse"));
    }
}
