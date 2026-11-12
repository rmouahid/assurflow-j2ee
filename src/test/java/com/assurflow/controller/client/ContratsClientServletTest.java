package com.assurflow.controller.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.assurflow.model.FrequencePaiement;
import org.junit.jupiter.api.Test;

class ContratsClientServletTest {

    @Test
    void uneFrequenceConnueEstLue() {
        assertEquals(FrequencePaiement.MENSUELLE, ContratsClientServlet.frequence("MENSUELLE"));
        assertEquals(FrequencePaiement.ANNUELLE, ContratsClientServlet.frequence(" ANNUELLE "));
    }

    @Test
    void uneFrequenceAbsenteOuInconnueDonneNull() {
        assertNull(ContratsClientServlet.frequence(null));
        assertNull(ContratsClientServlet.frequence(""));
        assertNull(ContratsClientServlet.frequence("HEBDOMADAIRE"));
        assertNull(ContratsClientServlet.frequence("mensuelle"));
    }
}
