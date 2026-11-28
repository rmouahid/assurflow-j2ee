package com.assurflow.controller.client;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.assurflow.ai.AssistantService;
import com.assurflow.ai.LlmIndisponibleException;
import com.assurflow.controller.BaseServlet;
import com.assurflow.controller.UtilisateurSession;
import com.assurflow.model.MessageIA;
import com.assurflow.model.Role;
import com.assurflow.service.RegleMetierException;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AssistantServletTest {

    private final AssistantService assistantService = mock(AssistantService.class);
    private final AssistantServlet servlet = new AssistantServlet(assistantService);
    private final HttpServletRequest req = mock(HttpServletRequest.class);
    private final HttpServletResponse resp = mock(HttpServletResponse.class);
    private final HttpSession session = mock(HttpSession.class);
    private final RequestDispatcher vue = mock(RequestDispatcher.class);

    @BeforeEach
    void connecterClient() {
        when(req.getSession(false)).thenReturn(session);
        when(req.getSession()).thenReturn(session);
        when(req.getContextPath()).thenReturn("");
        when(session.getAttribute(BaseServlet.UTILISATEUR))
                .thenReturn(new UtilisateurSession(9L, "Emma", "Garcia", Role.CLIENT, 12L));
        when(req.getRequestDispatcher("/WEB-INF/views/client/assistant.jsp")).thenReturn(vue);
    }

    @Test
    void afficheLHistoriqueDuClientDeLaSession() throws Exception {
        List<MessageIA> messages = List.of(new MessageIA());
        when(req.getParameter("clientId")).thenReturn("99");
        when(assistantService.historique(12L)).thenReturn(messages);
        when(assistantService.estConfigure()).thenReturn(true);

        servlet.doGet(req, resp);

        verify(req).setAttribute("messages", messages);
        verify(req).setAttribute("configure", true);
        verify(req).setAttribute("suggestions", AssistantServlet.SUGGESTIONS);
        verify(vue).forward(req, resp);
    }

    @Test
    void sansCleLaPageSAfficheQuandMeme() throws Exception {
        when(assistantService.estConfigure()).thenReturn(false);

        servlet.doGet(req, resp);

        verify(req).setAttribute("configure", false);
        verify(vue).forward(req, resp);
    }

    @Test
    void reafficheLaQuestionNonEnvoyeeUneSeuleFois() throws Exception {
        when(session.getAttribute(AssistantServlet.QUESTION_EN_ATTENTE)).thenReturn("Mes contrats ?");

        servlet.doGet(req, resp);

        verify(req).setAttribute("question", "Mes contrats ?");
        verify(session).removeAttribute(AssistantServlet.QUESTION_EN_ATTENTE);
    }

    @Test
    void envoieLaQuestionPourLeClientDeLaSessionPuisRedirige() throws Exception {
        when(req.getParameter("question")).thenReturn("Mes contrats ?");
        when(req.getParameter("clientId")).thenReturn("99");

        servlet.doPost(req, resp);

        verify(assistantService).repondre(12L, "Mes contrats ?");
        verify(resp).sendRedirect("/client/assistant");
        verify(session, never()).setAttribute(eq(BaseServlet.FLASH), any());
    }

    @Test
    void assistantIndisponibleDonneUnMessageEtGardeLaQuestion() throws Exception {
        when(req.getParameter("question")).thenReturn("Bonjour");
        when(assistantService.repondre(12L, "Bonjour"))
                .thenThrow(new LlmIndisponibleException("L'assistant n'est pas configuré."));

        servlet.doPost(req, resp);

        verify(session).setAttribute(eq(BaseServlet.FLASH),
                argThat(flash -> flash.toString().contains("L'assistant n'est pas configuré.")));
        verify(session).setAttribute(AssistantServlet.QUESTION_EN_ATTENTE, "Bonjour");
        verify(resp).sendRedirect("/client/assistant");
    }

    @Test
    void limiteHoraireDonneUnMessage() throws Exception {
        when(req.getParameter("question")).thenReturn("Encore ?");
        when(assistantService.repondre(12L, "Encore ?"))
                .thenThrow(new RegleMetierException("Vous avez atteint la limite de 20 messages par heure."));

        servlet.doPost(req, resp);

        verify(session).setAttribute(eq(BaseServlet.FLASH),
                argThat(flash -> flash.toString().contains("limite de 20 messages")));
        verify(resp).sendRedirect("/client/assistant");
    }

    @Test
    void sansClientDansLaSessionRepond404() throws Exception {
        when(session.getAttribute(BaseServlet.UTILISATEUR))
                .thenReturn(new UtilisateurSession(1L, "Alice", "Agent", Role.AGENT, null));

        servlet.doPost(req, resp);

        verify(resp).sendError(HttpServletResponse.SC_NOT_FOUND);
        verifyNoInteractions(assistantService);
    }
}
