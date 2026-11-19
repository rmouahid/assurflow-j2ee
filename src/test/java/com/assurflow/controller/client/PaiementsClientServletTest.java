package com.assurflow.controller.client;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.assurflow.controller.BaseServlet;
import com.assurflow.controller.UtilisateurSession;
import com.assurflow.model.Contrat;
import com.assurflow.model.Role;
import com.assurflow.service.ContratService;
import com.assurflow.service.PaiementService;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PaiementsClientServletTest {

    private final ContratService contratService = mock(ContratService.class);
    private final PaiementService paiementService = mock(PaiementService.class);
    private final PaiementsClientServlet servlet = new PaiementsClientServlet(contratService, paiementService);
    private final HttpServletRequest req = mock(HttpServletRequest.class);
    private final HttpServletResponse resp = mock(HttpServletResponse.class);
    private final RequestDispatcher vue = mock(RequestDispatcher.class);

    @BeforeEach
    void connecterClient() {
        HttpSession session = mock(HttpSession.class);
        when(req.getSession(false)).thenReturn(session);
        when(session.getAttribute(BaseServlet.UTILISATEUR))
                .thenReturn(new UtilisateurSession(9L, "Emma", "Garcia", Role.CLIENT, 12L));
        when(req.getRequestDispatcher("/WEB-INF/views/client/paiements.jsp")).thenReturn(vue);
    }

    @Test
    void prendLeClientDeLaSession() throws Exception {
        when(req.getParameter("clientId")).thenReturn("99");

        servlet.doGet(req, resp);

        verify(paiementService).resumeClient(12L);
        verifyNoInteractions(contratService);
        verify(vue).forward(req, resp);
    }

    @Test
    void refuseLesPaiementsDuContratDUnAutreClient() throws Exception {
        when(req.getParameter("contrat")).thenReturn("99");
        when(contratService.contratDuClient(99L, 12L)).thenReturn(Optional.empty());

        servlet.doGet(req, resp);

        verify(resp).sendError(HttpServletResponse.SC_NOT_FOUND);
        verifyNoInteractions(paiementService, vue);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "abc", "0", "-1"})
    void refuseUnIdentifiantDeContratInvalide(String filtre) throws Exception {
        when(req.getParameter("contrat")).thenReturn(filtre);

        servlet.doGet(req, resp);

        verify(resp).sendError(HttpServletResponse.SC_NOT_FOUND);
        verifyNoInteractions(contratService, paiementService, vue);
    }

    @Test
    void afficheLesPaiementsDUnContratDuClient() throws Exception {
        Contrat contrat = new Contrat();
        contrat.setId(7L);
        when(req.getParameter("contrat")).thenReturn("7");
        when(contratService.contratDuClient(7L, 12L)).thenReturn(Optional.of(contrat));

        servlet.doGet(req, resp);

        verify(paiementService).resumeClient(12L, 7L);
        verify(req).setAttribute("contrat", contrat);
        verify(vue).forward(req, resp);
    }
}
