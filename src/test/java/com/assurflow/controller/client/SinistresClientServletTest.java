package com.assurflow.controller.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.assurflow.model.TypeSinistre;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SinistresClientServletTest {

    @Test
    void unTypeConnuEstLu() {
        assertEquals(TypeSinistre.VOL, SinistresClientServlet.type("VOL"));
        assertEquals(TypeSinistre.DEGAT_DES_EAUX, SinistresClientServlet.type(" DEGAT_DES_EAUX "));
    }

    @Test
    void unTypeAbsentOuInconnuDonneNull() {
        assertNull(SinistresClientServlet.type(null));
        assertNull(SinistresClientServlet.type(""));
        assertNull(SinistresClientServlet.type("vol"));
        assertNull(SinistresClientServlet.type("TEMPETE"));
    }

    @Test
    void lesValeursSaisiesSontNettoyeesEtChaqueChampEstPresent() {
        HttpServletRequest req = mock(HttpServletRequest.class);
        when(req.getParameter("contrat")).thenReturn(" 12 ");
        when(req.getParameter("type")).thenReturn("VOL");

        Map<String, String> valeurs = SinistresClientServlet.valeursSaisies(req);

        assertEquals(List.copyOf(SinistresClientServlet.CHAMPS), List.copyOf(valeurs.keySet()));
        assertEquals("12", valeurs.get("contrat"));
        assertEquals("VOL", valeurs.get("type"));
        assertEquals("", valeurs.get("description"));
    }
}
