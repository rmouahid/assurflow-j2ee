package com.assurflow.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.assurflow.service.dto.InscriptionDemande;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class MotDePasseValidatorTest {

    private final MotDePasseValidator validator = new MotDePasseValidator();

    @Test
    void troisChampsValidesNeDonnentAucuneErreur() {
        assertTrue(validator.valider("secret123", "nouveau456", "nouveau456").isEmpty());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {""})
    void ancienObligatoire(String ancien) {
        assertEquals(Map.of("ancien", "L'ancien mot de passe est obligatoire."),
                validator.valider(ancien, "nouveau456", "nouveau456"));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "court1", "sanschiffre", "12345678"})
    void nouveauTropFaible(String nouveau) {
        assertEquals("Le mot de passe doit contenir au moins 8 caractères, dont une lettre et un chiffre.",
                validator.valider("secret123", nouveau, nouveau).get("nouveau"));
    }

    @Test
    void nouveauIdentiqueALAncien() {
        assertEquals(Map.of("nouveau", "Le nouveau mot de passe doit être différent de l'ancien."),
                validator.valider("secret123", "secret123", "secret123"));
    }

    @Test
    void confirmationDifferente() {
        assertEquals(Map.of("confirmation", "Les mots de passe ne correspondent pas."),
                validator.valider("secret123", "nouveau456", "nouveau457"));
    }

    @Test
    void memeRegleEtMemeMessageQuALInscription() {
        for (String motDePasse : List.of("court1", "sanschiffre", "12345678", "nouveau456")) {
            InscriptionDemande demande = new InscriptionDemande("jean@mail.fr", motDePasse, "Dupont", "Jean",
                    null, "1 rue de la Paix", "95000", "Cergy", LocalDate.of(2000, 1, 15));
            boolean refuseALInscription = new InscriptionValidator().valider(demande, motDePasse)
                    .containsKey("motDePasse");
            boolean refuseIci = validator.valider("secret123", motDePasse, motDePasse).containsKey("nouveau");

            assertEquals(refuseALInscription, refuseIci, motDePasse);
        }
    }

    @Test
    void lesErreursSontDansLOrdreDuFormulaire() {
        assertEquals(List.of("ancien", "nouveau", "confirmation"),
                List.copyOf(validator.valider(null, "court", "autre").keySet()));
    }
}
