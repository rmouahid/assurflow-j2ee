package com.assurflow.controller;

import com.assurflow.model.Utilisateur;
import com.assurflow.service.CompteService;
import com.assurflow.service.RegleMetierException;
import com.assurflow.util.Params;
import com.assurflow.validation.ConnexionValidator;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Connexion par e-mail et mot de passe. En cas d'erreur, le formulaire est
 * réaffiché avec l'e-mail saisi (jamais le mot de passe). Un e-mail inconnu et un
 * mauvais mot de passe donnent le même message.
 */
@WebServlet("/connexion")
public class ConnexionServlet extends BaseServlet {

    private static final String VUE = "common/connexion";

    /** Attribut de session posé par le filtre d'authentification : la page demandée avant la connexion. */
    static final String APRES_CONNEXION = "apresConnexion";

    /** Clé de l'erreur qui concerne le formulaire entier et non un champ. */
    static final String ERREUR_FORMULAIRE = "formulaire";

    private final ConnexionValidator validator = new ConnexionValidator();
    private final CompteService compteService = new CompteService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        UtilisateurSession connecte = utilisateurCourant(req);
        if (connecte != null) {
            redirect(req, resp, Accueils.cheminAccueil(connecte.role()));
            return;
        }
        render(req, resp, VUE);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        String email = Params.texte(req.getParameter("email"));
        String motDePasse = req.getParameter("motDePasse");

        Map<String, String> erreurs = validator.valider(email, motDePasse);
        if (erreurs.isEmpty()) {
            try {
                Utilisateur utilisateur = compteService.authentifier(email, motDePasse);
                ouvrirSession(req, utilisateur);
                redirect(req, resp, destination(req, utilisateur));
                return;
            } catch (RegleMetierException e) {
                erreurs.put(ERREUR_FORMULAIRE, e.getMessage());
            }
        }
        reafficher(req, resp, email, erreurs);
    }

    /**
     * Change l'identifiant de session (contre le vol de session), puis y range
     * l'utilisateur. Le jeton CSRF, déjà dans la session, est conservé.
     */
    private void ouvrirSession(HttpServletRequest req, Utilisateur utilisateur) {
        req.getSession();
        req.changeSessionId();
        req.getSession().setAttribute(UTILISATEUR, new UtilisateurSession(
                utilisateur.getId(), utilisateur.getPrenom(), utilisateur.getNom(),
                utilisateur.getRole(), compteService.clientIdDe(utilisateur)));
    }

    /** Page demandée avant la connexion (et on l'oublie), sinon accueil du rôle. */
    private String destination(HttpServletRequest req, Utilisateur utilisateur) {
        HttpSession session = req.getSession();
        Object memorise = session.getAttribute(APRES_CONNEXION);
        session.removeAttribute(APRES_CONNEXION);
        return Accueils.destinationApresConnexion(
                memorise instanceof String chemin ? chemin : null, utilisateur.getRole());
    }

    private void reafficher(HttpServletRequest req, HttpServletResponse resp, String email,
                            Map<String, String> erreurs) throws ServletException, IOException {
        Map<String, String> valeurs = new LinkedHashMap<>();
        valeurs.put("email", email == null ? "" : email);
        req.setAttribute("valeurs", valeurs);
        req.setAttribute("erreurs", erreurs);
        render(req, resp, VUE);
    }
}
