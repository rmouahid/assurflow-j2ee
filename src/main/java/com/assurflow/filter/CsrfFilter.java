package com.assurflow.filter;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Protection CSRF : aucun formulaire ne peut être soumis depuis un autre site.
 *
 * <p>Chaque session reçoit un jeton aléatoire ({@code csrfToken}), que les
 * formulaires renvoient dans le champ caché {@code _csrf} (fragment
 * {@code _csrf.jsp}). Tout {@code POST} sans le bon jeton reçoit une 403.
 *
 * <p>Formulaires de dépôt de fichiers ({@code multipart/form-data}) : le
 * filtre ne lit pas le corps, le jeton passe donc dans l'URL :
 * {@code action="…?_csrf=${sessionScope.csrfToken}"}.
 */
public class CsrfFilter implements Filter {

    /** Attribut de session qui porte le jeton. */
    public static final String ATTRIBUT_SESSION = "csrfToken";
    /** Paramètre envoyé par les formulaires. */
    public static final String PARAMETRE = "_csrf";

    private static final SecureRandom ALEA = new SecureRandom();

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest req = (HttpServletRequest) request;
        HttpServletResponse resp = (HttpServletResponse) response;

        String attendu = jetonDeSession(req.getSession());
        if ("POST".equalsIgnoreCase(req.getMethod()) && !jetonValide(attendu, jetonEnvoye(req))) {
            resp.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        chain.doFilter(request, response);
    }

    /** Renvoie le jeton de la session, en le créant au premier passage. */
    static String jetonDeSession(HttpSession session) {
        String jeton = (String) session.getAttribute(ATTRIBUT_SESSION);
        if (jeton == null) {
            byte[] octets = new byte[32];
            ALEA.nextBytes(octets);
            jeton = Base64.getUrlEncoder().withoutPadding().encodeToString(octets);
            session.setAttribute(ATTRIBUT_SESSION, jeton);
        }
        return jeton;
    }

    private static String jetonEnvoye(HttpServletRequest req) {
        String type = req.getContentType();
        if (type != null && type.toLowerCase().startsWith("multipart/form-data")) {
            return parametreDeLUrl(req.getQueryString());
        }
        return req.getParameter(PARAMETRE);
    }

    /** Lit {@code _csrf} dans la query string, sans toucher au corps de la requête. */
    static String parametreDeLUrl(String queryString) {
        if (queryString == null) {
            return null;
        }
        for (String paire : queryString.split("&")) {
            int egal = paire.indexOf('=');
            if (egal > 0 && PARAMETRE.equals(paire.substring(0, egal))) {
                return URLDecoder.decode(paire.substring(egal + 1), StandardCharsets.UTF_8);
            }
        }
        return null;
    }

    /** Comparaison en temps constant : la durée ne révèle rien du jeton attendu. */
    private static boolean jetonValide(String attendu, String envoye) {
        return envoye != null && MessageDigest.isEqual(
                attendu.getBytes(StandardCharsets.UTF_8), envoye.getBytes(StandardCharsets.UTF_8));
    }
}
