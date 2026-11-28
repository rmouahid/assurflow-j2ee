package com.assurflow.controller.agent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.assurflow.model.StatutSinistre;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class SinistresServletTest {

    @Test
    void lesBoutonsSuiventLeTableauDesTransitions() {
        assertEquals(Set.of("prendre"), SinistresServlet.actionsPossibles(StatutSinistre.DECLARE));
        assertEquals(Set.of("accepter", "refuser"), SinistresServlet.actionsPossibles(StatutSinistre.EN_ANALYSE));
        assertEquals(Set.of("indemniser"), SinistresServlet.actionsPossibles(StatutSinistre.ACCEPTE));
    }

    @ParameterizedTest
    @EnumSource(value = StatutSinistre.class, names = {"REFUSE", "INDEMNISE"})
    void unDossierClosNeProposePlusRien(StatutSinistre statut) {
        assertTrue(SinistresServlet.actionsPossibles(statut).isEmpty());
    }

    @Test
    void chaqueBoutonCorrespondAUneActionAccepteeEnPost() {
        for (StatutSinistre statut : StatutSinistre.values()) {
            assertTrue(SinistresServlet.ACTIONS.containsAll(SinistresServlet.actionsPossibles(statut)), statut.name());
        }
        assertTrue(SinistresServlet.ACTIONS.contains("commenter"));
    }

    @Test
    void lesFiltresVidesNeSontPasRepris() {
        Map<String, String> valeurs = new LinkedHashMap<>();
        valeurs.put("q", "SIN-2026");
        valeurs.put("statut", "");
        valeurs.put("mes", "1");

        assertEquals("?q=SIN-2026&mes=1", SinistresServlet.filtresUrl(valeurs));
    }
}
