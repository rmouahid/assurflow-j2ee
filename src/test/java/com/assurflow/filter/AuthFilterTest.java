package com.assurflow.filter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.assurflow.controller.BaseServlet;
import com.assurflow.controller.Flash;
import com.assurflow.controller.UtilisateurSession;
import com.assurflow.model.Role;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AuthFilterTest {

    private final AuthFilter filtre = new AuthFilter();
    private final HttpServletRequest req = mock(HttpServletRequest.class);
    private final HttpServletResponse resp = mock(HttpServletResponse.class);
    private final FilterChain chain = mock(FilterChain.class);
    private final Map<String, Object> session = new HashMap<>();

    @BeforeEach
    void preparer() {
        HttpSession http = mock(HttpSession.class);
        when(http.getAttribute(anyString())).thenAnswer(i -> session.get(i.getArgument(0, String.class)));
        doAnswer(i -> session.put(i.getArgument(0), i.getArgument(1))).when(http).setAttribute(anyString(), any());
        when(req.getSession()).thenReturn(http);
        when(req.getSession(false)).thenReturn(http);
        when(req.getContextPath()).thenReturn("/assurflow");
        when(req.getMethod()).thenReturn("GET");
    }

    /** Requête vers {@code servletPath + pathInfo}, dont l'adresse brute est {@code adresseBrute}. */
    private void demande(String servletPath, String pathInfo, String adresseBrute, String query) {
        when(req.getServletPath()).thenReturn(servletPath);
        when(req.getPathInfo()).thenReturn(pathInfo);
        when(req.getRequestURI()).thenReturn("/assurflow" + adresseBrute);
        when(req.getQueryString()).thenReturn(query);
    }

    private void connecte(Role role) {
        session.put(BaseServlet.UTILISATEUR, new UtilisateurSession(1L, "Bruno", "Leroy", role, null));
    }

    @Test
    void unVisiteurEstRenvoyeVersLaConnexionAvecLaPageDemandeeMemorisee() throws Exception {
        demande("/agent", "/contrats", "/agent/contrats", "page=2&q=a%20b");

        filtre.doFilter(req, resp, chain);

        verify(resp).sendRedirect("/assurflow/connexion");
        verify(chain, never()).doFilter(any(), any());
        assertEquals("/agent/contrats?page=2&q=a%20b", session.get(BaseServlet.APRES_CONNEXION));
        assertEquals(new Flash("warning", "Veuillez vous connecter."), session.get(BaseServlet.FLASH));
    }

    @Test
    void laPageMemoriseeConserveLAdresseBruteEtNonLeCheminDecode() throws Exception {
        demande("/agent", "/contrats/a b", "/agent/contrats/a%20b", null);

        filtre.doFilter(req, resp, chain);

        assertEquals("/agent/contrats/a%20b", session.get(BaseServlet.APRES_CONNEXION));
    }

    @Test
    void unPostDeVisiteurEstRenvoyeSansMemoriserLaPage() throws Exception {
        when(req.getMethod()).thenReturn("POST");
        demande("/client", "/demandes", "/client/demandes", null);

        filtre.doFilter(req, resp, chain);

        verify(resp).sendRedirect("/assurflow/connexion");
        assertNull(session.get(BaseServlet.APRES_CONNEXION));
        assertEquals(new Flash("warning", "Veuillez vous connecter."), session.get(BaseServlet.FLASH));
    }

    @Test
    void unVisiteurSansAucuneSessionEstAussiRenvoye() throws Exception {
        when(req.getSession(false)).thenReturn(null);
        demande("/client", "/accueil", "/client/accueil", null);

        filtre.doFilter(req, resp, chain);

        verify(resp).sendRedirect("/assurflow/connexion");
        verify(chain, never()).doFilter(any(), any());
    }

    @Test
    void unClientNEntrePasDansLEspaceAgentEtRecoitUne403() throws Exception {
        connecte(Role.CLIENT);
        demande("/agent", "/accueil", "/agent/accueil", null);

        filtre.doFilter(req, resp, chain);

        verify(resp).sendError(HttpServletResponse.SC_FORBIDDEN);
        verify(chain, never()).doFilter(any(), any());
        verify(resp, never()).sendRedirect(anyString());
    }

    @Test
    void unAgentNEntrePasDansLEspaceAdmin() throws Exception {
        connecte(Role.AGENT);
        demande("/admin", "/accueil", "/admin/accueil", null);

        filtre.doFilter(req, resp, chain);

        verify(resp).sendError(HttpServletResponse.SC_FORBIDDEN);
    }

    @Test
    void unAdminOuvreLEspaceAgentSansErreur() throws Exception {
        connecte(Role.ADMIN);
        demande("/agent", "/accueil", "/agent/accueil", null);

        filtre.doFilter(req, resp, chain);

        verify(chain).doFilter(req, resp);
        verify(resp, never()).sendError(403);
    }

    @Test
    void laPageAutoriseeEstServieSansMiseEnCache() throws Exception {
        connecte(Role.CLIENT);
        demande("/client", "/accueil", "/client/accueil", null);

        filtre.doFilter(req, resp, chain);

        verify(resp).setHeader("Cache-Control", "no-store");
        verify(chain).doFilter(req, resp);
    }

    @Test
    void leControleSuitLeCheminDecodeEtNonLAdresseBrute() throws Exception {
        connecte(Role.CLIENT);
        // Adresse brute qui ne commence pas par /agent/, mais que le serveur mappe sur /agent/*.
        demande("/agent", "/contrats", "/%61gent/contrats", null);

        filtre.doFilter(req, resp, chain);

        verify(resp).sendError(HttpServletResponse.SC_FORBIDDEN);
        verify(chain, never()).doFilter(any(), any());
    }

    @Test
    void lEspaceSansPathInfoEstControleLuiAussi() throws Exception {
        connecte(Role.CLIENT);
        demande("/admin", null, "/admin", null);

        filtre.doFilter(req, resp, chain);

        verify(resp).sendError(HttpServletResponse.SC_FORBIDDEN);
    }
}
