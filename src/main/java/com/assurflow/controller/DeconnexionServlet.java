package com.assurflow.controller;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;

/**
 * Déconnexion : détruit la session, puis renvoie vers la connexion avec un
 * message. POST uniquement ; un GET reçoit la réponse 405 de {@code HttpServlet}.
 */
@WebServlet("/deconnexion")
public class DeconnexionServlet extends BaseServlet {

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        HttpSession session = req.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        // Le message est rangé dans une nouvelle session, créée par flash().
        flash(req, "info", "Vous êtes déconnecté.");
        redirect(req, resp, "/connexion");
    }
}
