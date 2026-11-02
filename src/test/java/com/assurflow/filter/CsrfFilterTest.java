package com.assurflow.filter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CsrfFilterTest {

    private final CsrfFilter filtre = new CsrfFilter();
    private final HttpServletRequest req = mock(HttpServletRequest.class);
    private final HttpServletResponse resp = mock(HttpServletResponse.class);
    private final FilterChain chain = mock(FilterChain.class);
    private final Map<String, Object> attributs = new HashMap<>();

    @BeforeEach
    void session() {
        HttpSession session = mock(HttpSession.class);
        when(session.getAttribute(anyString())).thenAnswer(i -> attributs.get(i.getArgument(0, String.class)));
        doAnswer(i -> attributs.put(i.getArgument(0), i.getArgument(1)))
                .when(session).setAttribute(anyString(), any());
        when(req.getSession()).thenReturn(session);
    }

    private String jeton() {
        return (String) attributs.get(CsrfFilter.ATTRIBUT_SESSION);
    }

    @Test
    void getPasseEtCreeLeJeton() throws Exception {
        when(req.getMethod()).thenReturn("GET");

        filtre.doFilter(req, resp, chain);

        verify(chain).doFilter(req, resp);
        // 32 octets en Base64 URL sans padding : 43 caractères.
        assertEquals(43, jeton().length());
        assertTrue(jeton().matches("[A-Za-z0-9_-]+"));
    }

    @Test
    void leJetonResteLeMemePendantLaSession() throws Exception {
        when(req.getMethod()).thenReturn("GET");
        filtre.doFilter(req, resp, chain);
        String premier = jeton();

        filtre.doFilter(req, resp, chain);

        assertEquals(premier, jeton());
    }

    @Test
    void deuxSessionsOntDesJetonsDifferents() {
        Map<String, Object> autre = new HashMap<>();
        HttpSession s1 = mock(HttpSession.class);
        HttpSession s2 = mock(HttpSession.class);
        doAnswer(i -> autre.put("1", i.getArgument(1))).when(s1).setAttribute(anyString(), any());
        doAnswer(i -> autre.put("2", i.getArgument(1))).when(s2).setAttribute(anyString(), any());

        assertNotEquals(CsrfFilter.jetonDeSession(s1), CsrfFilter.jetonDeSession(s2));
    }

    @Test
    void postAvecLeBonJetonPasse() throws Exception {
        attributs.put(CsrfFilter.ATTRIBUT_SESSION, "jeton-de-session");
        when(req.getMethod()).thenReturn("POST");
        when(req.getParameter("_csrf")).thenReturn("jeton-de-session");

        filtre.doFilter(req, resp, chain);

        verify(chain).doFilter(req, resp);
        verify(resp, never()).sendError(403);
    }

    @Test
    void postSansJetonRecoit403() throws Exception {
        attributs.put(CsrfFilter.ATTRIBUT_SESSION, "jeton-de-session");
        when(req.getMethod()).thenReturn("POST");

        filtre.doFilter(req, resp, chain);

        verify(resp).sendError(403);
        verify(chain, never()).doFilter(any(), any());
    }

    @Test
    void postAvecUnMauvaisJetonRecoit403() throws Exception {
        attributs.put(CsrfFilter.ATTRIBUT_SESSION, "jeton-de-session");
        when(req.getMethod()).thenReturn("POST");
        when(req.getParameter("_csrf")).thenReturn("jeton-de-session-forge");

        filtre.doFilter(req, resp, chain);

        verify(resp).sendError(403);
        verify(chain, never()).doFilter(any(), any());
    }

    @Test
    void multipartLitLeJetonDansLUrl() throws Exception {
        attributs.put(CsrfFilter.ATTRIBUT_SESSION, "jeton-de-session");
        when(req.getMethod()).thenReturn("POST");
        when(req.getContentType()).thenReturn("multipart/form-data; boundary=xyz");
        when(req.getQueryString()).thenReturn("id=12&_csrf=jeton-de-session");

        filtre.doFilter(req, resp, chain);

        verify(chain).doFilter(req, resp);
        verify(req, never()).getParameter(anyString());
    }

    @Test
    void multipartSansJetonDansLUrlRecoit403() throws Exception {
        attributs.put(CsrfFilter.ATTRIBUT_SESSION, "jeton-de-session");
        when(req.getMethod()).thenReturn("POST");
        when(req.getContentType()).thenReturn("multipart/form-data; boundary=xyz");
        when(req.getQueryString()).thenReturn("id=12");

        filtre.doFilter(req, resp, chain);

        verify(resp).sendError(403);
    }

    @Test
    void lectureDuParametreDansLUrl() {
        assertEquals("a b", CsrfFilter.parametreDeLUrl("x=1&_csrf=a%20b"));
        assertNull(CsrfFilter.parametreDeLUrl("x_csrf=1&csrf=2"));
        assertNull(CsrfFilter.parametreDeLUrl(null));
    }
}
