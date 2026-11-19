package com.assurflow.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.assurflow.model.TypeSinistre;
import com.assurflow.service.dto.SinistreDemande;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class SinistreValidatorTest {

    private static final LocalDate AUJOURDHUI = LocalDate.of(2026, 11, 19);
    private static final String DESCRIPTION = "Dégât des eaux dans la cuisine après une fuite.";

    private final SinistreValidator validator = new SinistreValidator();

    private Map<String, String> valider(TypeSinistre type, LocalDate date, BigDecimal montant, String description) {
        return validator.valider(new SinistreDemande(10L, 5L, type, date, montant, description), AUJOURDHUI);
    }

    @Test
    void uneDeclarationCorrecteNaPasDErreur() {
        assertTrue(valider(TypeSinistre.DEGAT_DES_EAUX, AUJOURDHUI, new BigDecimal("1200"), DESCRIPTION).isEmpty());
    }

    @Test
    void leTypeEstObligatoire() {
        assertEquals(Map.of("typeSinistre", "Choisissez un type de sinistre."),
                valider(null, AUJOURDHUI, BigDecimal.TEN, DESCRIPTION));
    }

    @Test
    void laDateEstObligatoireEtPasDansLeFutur() {
        String message = "La date doit être comprise dans la période du contrat et ne pas être future.";
        assertEquals(Map.of("dateSurvenance", message), valider(TypeSinistre.VOL, null, BigDecimal.TEN, DESCRIPTION));
        assertEquals(Map.of("dateSurvenance", message),
                valider(TypeSinistre.VOL, AUJOURDHUI.plusDays(1), BigDecimal.TEN, DESCRIPTION));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"0", "0.00", "-15"})
    void leMontantDoitEtrePositif(BigDecimal montant) {
        assertEquals(Map.of("montantEstime", "Le montant estimé doit être positif."),
                valider(TypeSinistre.VOL, AUJOURDHUI, montant, DESCRIPTION));
    }

    @Test
    void laDescriptionFaitEntre20Et2000Caracteres() {
        String message = "Décrivez le sinistre en 20 caractères au moins.";
        assertEquals(Map.of("description", message), valider(TypeSinistre.VOL, AUJOURDHUI, BigDecimal.TEN, null));
        assertEquals(Map.of("description", message),
                valider(TypeSinistre.VOL, AUJOURDHUI, BigDecimal.TEN, "   trop court        "));
        assertEquals(Map.of("description", message),
                valider(TypeSinistre.VOL, AUJOURDHUI, BigDecimal.TEN, "a".repeat(2001)));
        assertTrue(valider(TypeSinistre.VOL, AUJOURDHUI, BigDecimal.TEN, "a".repeat(20)).isEmpty());
        assertTrue(valider(TypeSinistre.VOL, AUJOURDHUI, BigDecimal.TEN, "a".repeat(2000)).isEmpty());
    }

    @Test
    void lesErreursSuiventLOrdreDuFormulaire() {
        assertEquals(List.of("typeSinistre", "dateSurvenance", "montantEstime", "description"),
                List.copyOf(valider(null, null, null, null).keySet()));
    }
}
