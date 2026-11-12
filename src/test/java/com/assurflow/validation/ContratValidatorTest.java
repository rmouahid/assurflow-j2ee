package com.assurflow.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.assurflow.model.FrequencePaiement;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ContratValidatorTest {

    private static final LocalDate AUJOURDHUI = LocalDate.of(2026, 11, 12);

    private final ContratValidator validator = new ContratValidator();

    private Map<String, String> valider(Set<Long> garanties, LocalDate debut, FrequencePaiement frequence) {
        return validator.valider(garanties, debut, frequence, AUJOURDHUI);
    }

    @Test
    void uneSaisieValideNeDonneAucuneErreur() {
        assertTrue(valider(Set.of(1L, 2L), AUJOURDHUI.plusDays(3), FrequencePaiement.MENSUELLE).isEmpty());
    }

    @Test
    void laDateDuJourEstAcceptee() {
        assertTrue(valider(Set.of(1L), AUJOURDHUI, FrequencePaiement.ANNUELLE).isEmpty());
    }

    @Test
    void aucuneGarantieCocheeEstUneErreur() {
        assertEquals(Map.of("garanties", "Choisissez au moins une garantie."),
                valider(Set.of(), AUJOURDHUI, FrequencePaiement.ANNUELLE));
        assertEquals(Map.of("garanties", "Choisissez au moins une garantie."),
                valider(null, AUJOURDHUI, FrequencePaiement.ANNUELLE));
    }

    @Test
    void uneDatePasseeEstUneErreur() {
        assertEquals(Map.of("dateDebut", "La date de début doit être aujourd'hui ou plus tard."),
                valider(Set.of(1L), AUJOURDHUI.minusDays(1), FrequencePaiement.ANNUELLE));
    }

    @Test
    void uneDateAbsenteOuIllisibleEstUneErreur() {
        assertEquals(Map.of("dateDebut", "La date de début doit être aujourd'hui ou plus tard."),
                valider(Set.of(1L), null, FrequencePaiement.ANNUELLE));
    }

    @Test
    void uneFrequenceAbsenteOuInconnueEstUneErreur() {
        assertEquals(Map.of("frequencePaiement", "Choisissez une fréquence de paiement."),
                valider(Set.of(1L), AUJOURDHUI, null));
    }

    @Test
    void toutesLesErreursSontRenvoyeesDansLOrdreDuFormulaire() {
        Map<String, String> erreurs = valider(Set.of(), null, null);
        assertEquals(List.of("garanties", "dateDebut", "frequencePaiement"), List.copyOf(erreurs.keySet()));
    }
}
