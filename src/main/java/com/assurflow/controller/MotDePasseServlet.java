package com.assurflow.controller;

import com.assurflow.service.CompteService;
import com.assurflow.service.RegleMetierException;
import com.assurflow.validation.MotDePasseValidator;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * « Changer mon mot de passe » : l'utilisateur connecté saisit son ancien mot de passe,
 * le nouveau et sa confirmation.
 *
 * <p>Le compte modifié est toujours celui de la session. Les mots de passe sont lus tels
 * quels (sans {@code Params.texte}, qui retirerait les espaces) et ne sont jamais réaffichés.
 */
@WebServlet("/client/profil/mot-de-passe")
public class MotDePasseServlet extends BaseServlet {

    private static final String VUE = "client/mot-de-passe";

    private final MotDePasseValidator validator = new MotDePasseValidator();
    private final CompteService compteService = new CompteService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        afficher(req, resp, new LinkedHashMap<>());
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        UtilisateurSession connecte = utilisateurCourant(req);
        if (connecte == null) {
            notFound(resp);
            return;
        }

        String ancien = req.getParameter("ancien");
        String nouveau = req.getParameter("nouveau");
        String confirmation = req.getParameter("confirmation");

        Map<String, String> erreurs = validator.valider(ancien, nouveau, confirmation);
        if (erreurs.isEmpty()) {
            try {
                compteService.changerMotDePasse(connecte.id(), ancien, nouveau);
                flash(req, "success", "Votre mot de passe a été modifié.");
                redirect(req, resp, "/client/profil");
                return;
            } catch (RegleMetierException e) {
                if (!CompteService.ANCIEN_MOT_DE_PASSE_INCORRECT.equals(e.getMessage())) {
                    notFound(resp);
                    return;
                }
                erreurs.put("ancien", e.getMessage());
            }
        }
        afficher(req, resp, erreurs);
    }

    private void afficher(HttpServletRequest req, HttpServletResponse resp, Map<String, String> erreurs)
            throws ServletException, IOException {
        req.setAttribute("erreurs", erreurs);
        render(req, resp, VUE);
    }
}
