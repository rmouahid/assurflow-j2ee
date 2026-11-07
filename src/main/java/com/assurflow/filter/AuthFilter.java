package com.assurflow.filter;

import com.assurflow.controller.BaseServlet;
import com.assurflow.controller.Flash;
import com.assurflow.controller.UtilisateurSession;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;

/**
 * Protège {@code /client/*}, {@code /agent/*} et {@code /admin/*} : il faut être
 * connecté, avec le bon rôle ({@link ControleAcces}). Dernier filtre de la chaîne
 * (voir {@code web.xml}).
 *
 * <ul>
 *   <li>Visiteur : renvoyé vers {@code /connexion} ; si c'est un GET, la page
 *       demandée est mémorisée (attribut de session {@link BaseServlet#APRES_CONNEXION}) pour y
 *       revenir après la connexion.</li>
 *   <li>Connecté avec un mauvais rôle : réponse 403.</li>
 *   <li>Sinon : la page est servie avec {@code Cache-Control: no-store}, pour que le
 *       bouton Retour du navigateur ne la montre pas après une déconnexion.</li>
 * </ul>
 */
public class AuthFilter implements Filter {

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest req = (HttpServletRequest) request;
        HttpServletResponse resp = (HttpServletResponse) response;

        UtilisateurSession utilisateur = utilisateurConnecte(req);
        if (utilisateur == null) {
            HttpSession session = req.getSession();
            if ("GET".equalsIgnoreCase(req.getMethod())) {
                session.setAttribute(BaseServlet.APRES_CONNEXION, pageDemandee(req));
            }
            session.setAttribute(BaseServlet.FLASH, new Flash("warning", "Veuillez vous connecter."));
            resp.sendRedirect(req.getContextPath() + "/connexion");
            return;
        }
        if (!ControleAcces.autorise(cheminControle(req), utilisateur.role())) {
            resp.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        resp.setHeader("Cache-Control", "no-store");
        chain.doFilter(request, response);
    }

    private static UtilisateurSession utilisateurConnecte(HttpServletRequest req) {
        HttpSession session = req.getSession(false);
        return session == null ? null : (UtilisateurSession) session.getAttribute(BaseServlet.UTILISATEUR);
    }

    /**
     * Chemin sur lequel porte le contrôle d'accès : celui que le serveur a décodé et
     * normalisé pour choisir la servlet ({@code getServletPath} puis {@code getPathInfo}).
     * L'adresse brute ne convient pas : {@code /%61gent/contrats} et {@code /agent;x=1/contrats}
     * atteignent l'espace agent sans commencer par {@code /agent/}.
     */
    static String cheminControle(HttpServletRequest req) {
        String info = req.getPathInfo();
        return req.getServletPath() + (info == null ? "" : info);
    }

    /**
     * Page demandée telle que le navigateur l'a envoyée, avec sa query string et sans le
     * chemin de l'application ({@code /agent/contrats?page=2}), pour la redirection après connexion.
     */
    static String pageDemandee(HttpServletRequest req) {
        String uri = req.getRequestURI();
        String contexte = req.getContextPath();
        String chemin = uri.startsWith(contexte) ? uri.substring(contexte.length()) : uri;
        String query = req.getQueryString();
        return query == null ? chemin : chemin + "?" + query;
    }
}
