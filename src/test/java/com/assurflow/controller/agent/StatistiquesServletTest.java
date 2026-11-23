package com.assurflow.controller.agent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.assurflow.dao.dto.PointMensuel;
import com.assurflow.model.StatutContrat;
import com.assurflow.model.StatutSinistre;
import com.assurflow.model.TypeSinistre;
import com.assurflow.service.dto.TableauAgent;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class StatistiquesServletTest {

    private static TableauAgent tableau() {
        Map<StatutContrat, Long> contrats = new EnumMap<>(StatutContrat.class);
        for (StatutContrat statut : StatutContrat.values()) {
            contrats.put(statut, 0L);
        }
        contrats.put(StatutContrat.ACTIF, 4L);
        Map<StatutSinistre, Long> sinistres = new EnumMap<>(StatutSinistre.class);
        sinistres.put(StatutSinistre.DECLARE, 1L);
        Map<TypeSinistre, Long> types = new EnumMap<>(TypeSinistre.class);
        types.put(TypeSinistre.DEGAT_DES_EAUX, 2L);
        Map<String, Long> clients = new LinkedHashMap<>();
        clients.put("Assurance <b>auto</b>", 3L);
        List<PointMensuel> mois = List.of(new PointMensuel(YearMonth.of(2026, 1), BigDecimal.valueOf(5)),
                new PointMensuel(YearMonth.of(2026, 2), BigDecimal.ZERO));
        return new TableauAgent(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 2, 28), 10, 2, 4, 1,
                contrats, mois, sinistres, types, clients);
    }

    @Test
    @SuppressWarnings("unchecked")
    void chaqueGraphiqueALesLibellesEtLesValeursDansLeMemeOrdre() {
        Map<String, Object> donnees = StatistiquesServlet.donneesGraphiques(tableau());

        assertEquals(List.of("contratsParStatut", "contratsParMois", "sinistresParStatut", "sinistresParType",
                "clientsParType"), List.copyOf(donnees.keySet()));
        Map<String, Object> contrats = (Map<String, Object>) donnees.get("contratsParStatut");
        assertEquals(List.of("En attente", "Actif", "Suspendu", "Expiré", "Résilié"), contrats.get("labels"));
        assertEquals(List.of(0L, 4L, 0L, 0L, 0L), contrats.get("valeurs"));
        Map<String, Object> mois = (Map<String, Object>) donnees.get("contratsParMois");
        assertEquals(List.of("janv. 2026", "févr. 2026"), mois.get("labels"));
        Map<String, Object> types = (Map<String, Object>) donnees.get("sinistresParType");
        assertEquals(List.of("Dégât des eaux"), types.get("labels"));
    }

    @Test
    void leJsonNePeutPasFermerLaBaliseScript() {
        String json = StatistiquesServlet.json(StatistiquesServlet.donneesGraphiques(tableau()));

        assertFalse(json.contains("<"));
        assertTrue(json.contains("Assurance \\u003cb>auto\\u003c/b>"));
        assertTrue(json.contains("\"valeurs\":[0,4,0,0,0]"));
    }

    @Test
    void lesStatutsSontAffichesEnFrancais() {
        assertEquals("Expiré", StatistiquesServlet.libelleContrat(StatutContrat.EXPIRE));
        assertEquals("En analyse", StatistiquesServlet.libelleSinistre(StatutSinistre.EN_ANALYSE));
    }
}
