package com.assurflow.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.assurflow.service.dto.GarantieDemande;
import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.Test;

class GarantieValidatorTest {

    private final GarantieValidator validator = new GarantieValidator();

    private static BigDecimal m(String valeur) {
        return new BigDecimal(valeur);
    }

    private Map<String, String> valider(String code, String nom, String plafond, String franchise, String tarif) {
        return validator.valider(new GarantieDemande(code, nom, "", plafond == null ? null : m(plafond),
                franchise == null ? null : m(franchise), tarif == null ? null : m(tarif)));
    }

    @Test
    void uneSaisieValideNeDonneAucuneErreur() {
        assertTrue(valider("BRIS_DE_GLACE", "Bris de glace", "1000", "0", "30").isEmpty());
    }

    @Test
    void leCodeDoitEtreEnMajusculesDe2A30Caracteres() {
        assertEquals(GarantieValidator.CODE, valider(null, "Vol", "1000", "0", "30").get("code"));
        assertEquals(GarantieValidator.CODE, valider("V", "Vol", "1000", "0", "30").get("code"));
        assertEquals(GarantieValidator.CODE, valider("vol", "Vol", "1000", "0", "30").get("code"));
        assertEquals(GarantieValidator.CODE, valider("VOL2", "Vol", "1000", "0", "30").get("code"));
        assertEquals(GarantieValidator.CODE, valider("A".repeat(31), "Vol", "1000", "0", "30").get("code"));
        assertTrue(valider("A".repeat(30), "Vol", "1000", "0", "30").isEmpty());
    }

    @Test
    void leNomEstObligatoireEtLimiteACentCaracteres() {
        assertEquals(GarantieValidator.NOM, valider("VOL", null, "1000", "0", "30").get("nom"));
        assertEquals(GarantieValidator.NOM, valider("VOL", "  ", "1000", "0", "30").get("nom"));
        assertEquals(GarantieValidator.NOM, valider("VOL", "x".repeat(101), "1000", "0", "30").get("nom"));
        assertTrue(valider("VOL", "x".repeat(100), "1000", "0", "30").isEmpty());
    }

    @Test
    void lePlafondEtLeTarifDoiventEtrePositifs() {
        assertEquals(GarantieValidator.PLAFOND, valider("VOL", "Vol", "0", "0", "30").get("plafond"));
        assertEquals(GarantieValidator.PLAFOND, valider("VOL", "Vol", null, "0", "30").get("plafond"));
        assertEquals(GarantieValidator.TARIF, valider("VOL", "Vol", "1000", "0", "0").get("tarifAnnuel"));
        assertEquals(GarantieValidator.TARIF, valider("VOL", "Vol", "1000", "0", null).get("tarifAnnuel"));
    }

    @Test
    void laFranchiseEstPositiveOuNulleEtInferieureAuPlafond() {
        assertTrue(valider("VOL", "Vol", "1000", "999.99", "30").isEmpty());
        assertEquals(GarantieValidator.FRANCHISE, valider("VOL", "Vol", "1000", "1000", "30").get("franchise"));
        assertEquals(GarantieValidator.FRANCHISE, valider("VOL", "Vol", "1000", "-1", "30").get("franchise"));
        assertEquals(GarantieValidator.FRANCHISE, valider("VOL", "Vol", "1000", null, "30").get("franchise"));
    }
}
