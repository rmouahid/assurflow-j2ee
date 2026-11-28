package com.assurflow.controller.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.assurflow.dao.dto.PointMensuel;
import com.assurflow.model.StatutContrat;
import com.assurflow.model.StatutSinistre;
import com.assurflow.model.TypeSinistre;
import com.assurflow.service.dto.TableauAdmin;
import com.assurflow.service.dto.TableauAgent;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class StatistiquesAdminServletTest {

    private static TableauAdmin tableau() {
        TableauAgent activite = new TableauAgent(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 2, 28), 10, 2, 4, 1,
                new EnumMap<>(StatutContrat.class), List.of(), new EnumMap<>(StatutSinistre.class),
                new EnumMap<>(TypeSinistre.class), new LinkedHashMap<>());
        List<PointMensuel> revenus = List.of(new PointMensuel(YearMonth.of(2026, 1), new BigDecimal("300.00")),
                new PointMensuel(YearMonth.of(2026, 2), BigDecimal.ZERO));
        return new TableauAdmin(activite, new BigDecimal("300.00"), new BigDecimal("1050.00"), BigDecimal.ZERO,
                revenus, null, new BigDecimal("0.2500"), new BigDecimal("0.5000"), new BigDecimal("0.1000"), 2.5);
    }

    @Test
    void lesTauxSontDansLOrdreDAffichage() {
        Map<String, BigDecimal> taux = StatistiquesAdminServlet.taux(tableau());

        assertEquals(List.of("Sinistralité", "Sinistres refusés", "Contrats renouvelés", "Échéances en retard"),
                List.copyOf(taux.keySet()));
        // pas de prime encaissée : la page affiche « — »
        assertNull(taux.get("Sinistralité"));
        assertEquals(new BigDecimal("0.2500"), taux.get("Sinistres refusés"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void leJsonAjouteLaCourbeDesRevenusAuxGraphiquesDActivite() {
        Map<String, Object> donnees = StatistiquesAdminServlet.donneesGraphiques(tableau());

        assertTrue(donnees.keySet().containsAll(List.of("contratsParStatut", "contratsParMois",
                "sinistresParStatut", "sinistresParType", "clientsParType")));
        Map<String, Object> revenus = (Map<String, Object>) donnees.get("revenusParMois");
        assertEquals(List.of("janv. 2026", "févr. 2026"), revenus.get("labels"));
        assertEquals(List.of(new BigDecimal("300.00"), BigDecimal.ZERO), revenus.get("valeurs"));
    }
}
