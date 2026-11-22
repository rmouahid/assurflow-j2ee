package com.assurflow.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.assurflow.service.dto.TypeAssuranceDemande;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class TypeAssuranceValidatorTest {

    private final TypeAssuranceValidator validator = new TypeAssuranceValidator();

    private static TypeAssuranceDemande demande(String code, String nom, String prix, Set<Long> garanties) {
        return new TypeAssuranceDemande(code, nom, "", prix == null ? null : new BigDecimal(prix), garanties);
    }

    @Test
    void uneDemandeValideNaAucuneErreur() {
        assertTrue(validator.valider(demande("ASSURANCE_ANIMAUX", "Animaux", "120.00", Set.of(1L))).isEmpty());
    }

    @Test
    void chaqueChampInvalideEstSignale() {
        Map<String, String> erreurs = validator.valider(demande("animaux", " ", "0", Set.of()));

        assertEquals(TypeAssuranceValidator.CODE, erreurs.get("code"));
        assertEquals(TypeAssuranceValidator.NOM, erreurs.get("nom"));
        assertEquals(TypeAssuranceValidator.PRIX_BASE, erreurs.get("prixBase"));
        assertEquals("Choisissez au moins une garantie.", erreurs.get("garanties"));
    }

    @Test
    void limitesDuCodeEtDuNom() {
        assertEquals(TypeAssuranceValidator.CODE,
                validator.valider(demande("A", "Nom", "1", Set.of(1L))).get("code"));
        assertTrue(validator.valider(demande("A".repeat(30), "Nom", "1", Set.of(1L))).isEmpty());
        assertEquals(TypeAssuranceValidator.CODE,
                validator.valider(demande("A".repeat(31), "Nom", "1", Set.of(1L))).get("code"));
        assertEquals(TypeAssuranceValidator.NOM,
                validator.valider(demande("AUTO", "n".repeat(101), "1", Set.of(1L))).get("nom"));
        assertEquals(TypeAssuranceValidator.PRIX_BASE,
                validator.valider(demande("AUTO", "Nom", null, Set.of(1L))).get("prixBase"));
    }
}
