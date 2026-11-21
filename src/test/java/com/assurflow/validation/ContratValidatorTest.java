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

    // --- Création par un agent (#54) ---------------------------------------------------

    private Map<String, String> validerAgent(String numero, Long typeId, Set<Long> garanties,
                                             LocalDate debut, LocalDate fin, String finSaisie,
                                             FrequencePaiement frequence) {
        return validator.validerAgent(numero, typeId, garanties, debut, fin, finSaisie, frequence);
    }

    @Test
    void uneCreationAgentValideNeDonneAucuneErreur() {
        assertTrue(validerAgent("CLI-000001", 1L, Set.of(1L), AUJOURDHUI, null, null,
                FrequencePaiement.MENSUELLE).isEmpty());
    }

    @Test
    void lAgentPeutSaisirUneDateDeDebutPassee() {
        LocalDate debut = AUJOURDHUI.minusMonths(2);
        assertTrue(validerAgent("CLI-000001", 1L, Set.of(1L), debut, debut.plusYears(1), "2027-09-12",
                FrequencePaiement.ANNUELLE).isEmpty());
    }

    @Test
    void lesChampsObligatoiresDeLAgent() {
        Map<String, String> erreurs = validerAgent("  ", null, Set.of(), null, null, "", null);
        assertEquals(List.of("numeroClient", "type", "garanties", "dateDebut", "frequencePaiement"),
                List.copyOf(erreurs.keySet()));
        assertEquals("Saisissez le numéro client (CLI-…).", erreurs.get("numeroClient"));
        assertEquals("La date de début est obligatoire.", erreurs.get("dateDebut"));
    }

    @Test
    void laDateDeFinDoitEtreApresLeDebut() {
        assertEquals(Map.of("dateFin", "La date de fin doit être après la date de début."),
                validerAgent("CLI-000001", 1L, Set.of(1L), AUJOURDHUI, AUJOURDHUI, "2026-11-12",
                        FrequencePaiement.ANNUELLE));
        assertEquals(Map.of("dateFin", "La date de fin doit être après la date de début."),
                validerAgent("CLI-000001", 1L, Set.of(1L), AUJOURDHUI, AUJOURDHUI.minusDays(1), "2026-11-11",
                        FrequencePaiement.ANNUELLE));
    }

    @Test
    void uneDateDeFinIllisibleEstUneErreurMaisAbsenteEstAcceptee() {
        assertEquals(Map.of("dateFin", "La date de fin n'est pas une date valide."),
                validerAgent("CLI-000001", 1L, Set.of(1L), AUJOURDHUI, null, "31/02/2027",
                        FrequencePaiement.ANNUELLE));
        assertTrue(validerAgent("CLI-000001", 1L, Set.of(1L), AUJOURDHUI, null, "   ",
                FrequencePaiement.ANNUELLE).isEmpty());
    }

    @Test
    void laModificationDUnContratActifExigeAuMoinsUneGarantie() {
        assertTrue(validator.validerGaranties(Set.of(1L)).isEmpty());
        assertEquals(Map.of("garanties", "Choisissez au moins une garantie."), validator.validerGaranties(Set.of()));
        assertEquals(Map.of("garanties", "Choisissez au moins une garantie."), validator.validerGaranties(null));
    }
}
