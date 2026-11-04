package com.assurflow.model;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class PaiementTest {

    private static Paiement echeance(LocalDate date, StatutPaiement statut) {
        Paiement p = new Paiement();
        p.setDateEcheance(date);
        p.setStatut(statut);
        return p;
    }

    @Test
    void uneEcheancePasseeEnAttenteEstEnRetard() {
        assertTrue(echeance(LocalDate.now().minusDays(1), StatutPaiement.EN_ATTENTE).isEnRetard());
    }

    @Test
    void uneEcheanceFutureNEstPasEnRetard() {
        assertFalse(echeance(LocalDate.now().plusDays(1), StatutPaiement.EN_ATTENTE).isEnRetard());
    }

    @Test
    void uneEcheanceDuJourNEstPasEnRetard() {
        assertFalse(echeance(LocalDate.now(), StatutPaiement.EN_ATTENTE).isEnRetard());
    }

    @Test
    void uneEcheancePasseeMaisPayeeNEstPasEnRetard() {
        assertFalse(echeance(LocalDate.now().minusMonths(2), StatutPaiement.PAYE).isEnRetard());
    }

    @Test
    void uneEcheancePasseeAnnuleeNEstPasEnRetard() {
        assertFalse(echeance(LocalDate.now().minusMonths(2), StatutPaiement.ANNULE).isEnRetard());
    }
}
