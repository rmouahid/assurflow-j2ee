package com.assurflow.controller.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.assurflow.ai.LlmIndisponibleException;
import com.assurflow.ai.SyntheseService;
import com.assurflow.controller.BaseServlet;
import com.assurflow.dao.dto.PointMensuel;
import com.assurflow.model.StatutContrat;
import com.assurflow.model.StatutSinistre;
import com.assurflow.model.TypeSinistre;
import com.assurflow.service.StatistiqueService;
import com.assurflow.service.dto.TableauAdmin;
import com.assurflow.service.dto.TableauAgent;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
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

    private final StatistiqueService statistiqueService = mock(StatistiqueService.class);
    private final SyntheseService syntheseService = mock(SyntheseService.class);
    private final StatistiquesAdminServlet servlet = new StatistiquesAdminServlet(statistiqueService, syntheseService);
    private final HttpServletRequest req = mock(HttpServletRequest.class);
    private final HttpServletResponse resp = mock(HttpServletResponse.class);
    private final HttpSession session = mock(HttpSession.class);

    private void posterAnalyse(String du, String au) {
        when(req.getServletPath()).thenReturn("/admin/statistiques/analyse");
        when(req.getContextPath()).thenReturn("");
        when(req.getSession()).thenReturn(session);
        when(req.getParameter("du")).thenReturn(du);
        when(req.getParameter("au")).thenReturn(au);
    }

    @Test
    void analyserGardeLaSyntheseDeLaPeriodePuisRevientSurLaPage() throws Exception {
        posterAnalyse("2026-01-01", "2026-02-28");
        TableauAdmin tableau = tableau();
        when(statistiqueService.tableauAdmin(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 2, 28))).thenReturn(tableau);
        when(syntheseService.analyser(tableau)).thenReturn("Synthèse.");

        servlet.doPost(req, resp);

        verify(session).setAttribute(StatistiquesAdminServlet.SYNTHESE, new StatistiquesAdminServlet.Synthese(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 2, 28), "Synthèse."));
        verify(resp).sendRedirect("/admin/statistiques?du=2026-01-01&au=2026-02-28#synthese-ia");
    }

    @Test
    void sansCleLAnalyseDonneUnMessage() throws Exception {
        posterAnalyse("2026-01-01", "2026-02-28");
        when(syntheseService.analyser(any())).thenThrow(new LlmIndisponibleException("L'assistant n'est pas configuré."));

        servlet.doPost(req, resp);

        verify(session).setAttribute(eq(BaseServlet.FLASH),
                argThat(flash -> flash.toString().contains("L'assistant n'est pas configuré.")));
        verify(session, never()).setAttribute(eq(StatistiquesAdminServlet.SYNTHESE), any());
        verify(resp).sendRedirect("/admin/statistiques?du=2026-01-01&au=2026-02-28");
    }

    @Test
    void periodeIllisibleNAppellePasLeModele() throws Exception {
        posterAnalyse("pas-une-date", "2026-02-28");

        servlet.doPost(req, resp);

        verifyNoInteractions(syntheseService, statistiqueService);
        verify(resp).sendRedirect("/admin/statistiques");
    }
}
