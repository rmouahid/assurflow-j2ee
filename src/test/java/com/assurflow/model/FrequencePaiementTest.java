package com.assurflow.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class FrequencePaiementTest {

    @Test
    void nombreDEcheancesParAn() {
        assertEquals(12, FrequencePaiement.MENSUELLE.echeancesParAn());
        assertEquals(4, FrequencePaiement.TRIMESTRIELLE.echeancesParAn());
        assertEquals(1, FrequencePaiement.ANNUELLE.echeancesParAn());
    }
}
