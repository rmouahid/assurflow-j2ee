package com.assurflow.controller;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;

/**
 * Base de toutes les servlets : rendu des vues, redirections, messages flash,
 * utilisateur courant et découpage de l'URL. Chaque fonctionnalité s'écrit
 * ainsi de la même façon (document de conception, section 5.2).
 */
public abstract class BaseServlet extends HttpServlet {

    /** Attribut de session (puis de requête) du message flash ({@link Flash}). */
    public static final String FLASH = "flash";
    /** Attribut de session de l'utilisateur connecté ({@link UtilisateurSession}). */
    public static final String UTILISATEUR = "utilisateur";

    /**
     * Attribut de session : page protégée demandée avant la connexion, posée par
     * {@code AuthFilter} et lue par {@code ConnexionServlet} pour y revenir ensuite.
     */
    public static final String APRES_CONNEXION = "apresConnexion";
    private static final String DOSSIER_VUES = "/WEB-INF/views/";

    /** Affiche la vue {@code /WEB-INF/views/<vue>.jsp}, avec le message flash en attente. */
    protected void render(HttpServletRequest req, HttpServletResponse resp, String vue)
            throws ServletException, IOException {
        HttpSession session = req.getSession(false);
        if (session != null && session.getAttribute(FLASH) != null) {
            req.setAttribute(FLASH, session.getAttribute(FLASH));
            session.removeAttribute(FLASH);
        }
        req.getRequestDispatcher(DOSSIER_VUES + vue + ".jsp").forward(req, resp);
    }

    /** Redirige vers {@code chemin}, relatif à la racine de l'application ({@code "/connexion"}). */
    protected void redirect(HttpServletRequest req, HttpServletResponse resp, String chemin)
            throws IOException {
        resp.sendRedirect(req.getContextPath() + chemin);
    }

    /** Enregistre un message à afficher sur la prochaine page rendue. */
    protected void flash(HttpServletRequest req, String type, String message) {
        req.getSession().setAttribute(FLASH, new Flash(type, message));
    }

    /** Renvoie l'utilisateur connecté, ou {@code null} pour un visiteur. */
    protected UtilisateurSession utilisateurCourant(HttpServletRequest req) {
        HttpSession session = req.getSession(false);
        return session == null ? null : (UtilisateurSession) session.getAttribute(UTILISATEUR);
    }

    /** Découpe le {@code pathInfo} sur {@code /} : {@code /12/modifier} donne {@code ["12", "modifier"]}. */
    protected List<String> segments(HttpServletRequest req) {
        String pathInfo = req.getPathInfo();
        if (pathInfo == null) {
            return List.of();
        }
        return Arrays.stream(pathInfo.split("/")).filter(s -> !s.isEmpty()).toList();
    }

    /** Répond 404 (page d'erreur de l'application). */
    protected void notFound(HttpServletResponse resp) throws IOException {
        resp.sendError(HttpServletResponse.SC_NOT_FOUND);
    }

    /** Répond 403 (page d'erreur de l'application). */
    protected void forbidden(HttpServletResponse resp) throws IOException {
        resp.sendError(HttpServletResponse.SC_FORBIDDEN);
    }
}
