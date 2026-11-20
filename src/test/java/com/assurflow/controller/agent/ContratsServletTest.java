package com.assurflow.controller.agent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.assurflow.model.StatutContrat;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ContratsServletTest {

    @Test
    void unStatutConnuEstLu() {
        assertEquals(StatutContrat.ACTIF, ContratsServlet.statut("ACTIF"));
        assertEquals(StatutContrat.EN_ATTENTE, ContratsServlet.statut(" EN_ATTENTE "));
    }

    @Test
    void unStatutInconnuEstIgnoreSansErreur() {
        assertNull(ContratsServlet.statut(null));
        assertNull(ContratsServlet.statut(""));
        assertNull(ContratsServlet.statut("PERDU"));
        assertNull(ContratsServlet.statut("actif"));
        assertNull(ContratsServlet.statut("<script>"));
    }

    private static Map<String, String> filtres(String q, String type, String statut, String du, String au) {
        Map<String, String> valeurs = new LinkedHashMap<>();
        valeurs.put("q", q);
        valeurs.put("type", type);
        valeurs.put("statut", statut);
        valeurs.put("du", du);
        valeurs.put("au", au);
        return valeurs;
    }

    @Test
    void sansFiltreLUrlNAPasDeParametre() {
        assertEquals("", ContratsServlet.parametresUrl(filtres("", "", "", "", "")));
    }

    @Test
    void lesFiltresRenseignesSontConservesEtEncodes() {
        assertEquals("?q=jean+dupont&statut=ACTIF&du=2026-01-01",
                ContratsServlet.parametresUrl(filtres("jean dupont", "", "ACTIF", "2026-01-01", "")));
        assertEquals("?q=a%26b%3Dc&type=3",
                ContratsServlet.parametresUrl(filtres("a&b=c", "3", "", "", "")));
    }

    @Test
    void lesCinqActionsDeStatutSontReconnues() {
        assertEquals(java.util.Set.of("activer", "refuser", "suspendre", "reactiver", "resilier"),
                ContratsServlet.ACTIONS.keySet());
    }

    @Test
    void leNumeroClientEstNormalise() {
        assertEquals("CLI-000001", ContratsServlet.normaliserNumero("  cli-000001 "));
        assertNull(ContratsServlet.normaliserNumero("   "));
        assertNull(ContratsServlet.normaliserNumero(null));
    }

    @Test
    void uneFrequenceInconnueEstIgnoree() {
        assertEquals(com.assurflow.model.FrequencePaiement.TRIMESTRIELLE, ContratsServlet.frequence("TRIMESTRIELLE"));
        assertNull(ContratsServlet.frequence("HEBDOMADAIRE"));
        assertNull(ContratsServlet.frequence(""));
    }
}
