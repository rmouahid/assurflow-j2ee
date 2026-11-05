package com.assurflow.controller;

import com.assurflow.service.CompteService;
import com.assurflow.service.RegleMetierException;
import com.assurflow.service.dto.InscriptionDemande;
import com.assurflow.util.Params;
import com.assurflow.validation.InscriptionValidator;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Création d'un compte client par un visiteur. En cas d'erreur, le formulaire
 * est réaffiché avec les valeurs saisies (sauf les mots de passe) et un message
 * sous chaque champ invalide.
 */
@WebServlet("/inscription")
public class InscriptionServlet extends BaseServlet {

    private static final String VUE = "common/inscription";

    /** Champs réaffichés après une erreur ; jamais les mots de passe. */
    private static final List<String> CHAMPS_REAFFICHES = List.of(
            "email", "nom", "prenom", "telephone", "adresse", "codePostal", "ville", "dateNaissance");

    private final InscriptionValidator validator = new InscriptionValidator();
    private final CompteService compteService = new CompteService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        render(req, resp, VUE);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        InscriptionDemande demande = new InscriptionDemande(
                Params.texte(req.getParameter("email")),
                motDePasse(req.getParameter("motDePasse")),
                Params.texte(req.getParameter("nom")),
                Params.texte(req.getParameter("prenom")),
                Params.texte(req.getParameter("telephone")),
                Params.texte(req.getParameter("adresse")),
                Params.texte(req.getParameter("codePostal")),
                Params.texte(req.getParameter("ville")),
                Params.date(req.getParameter("dateNaissance")));
        String confirmation = motDePasse(req.getParameter("confirmation"));

        Map<String, String> erreurs = validator.valider(demande, confirmation);
        if (!erreurs.containsKey("email") && compteService.emailExiste(demande.email())) {
            erreurs.put("email", CompteService.EMAIL_DEJA_UTILISE);
        }
        if (erreurs.isEmpty()) {
            try {
                compteService.inscrireClient(demande);
                flash(req, "success", "Votre compte a été créé. Vous pouvez vous connecter.");
                redirect(req, resp, "/connexion");
                return;
            } catch (RegleMetierException e) {
                erreurs.put("email", e.getMessage());
            }
        }
        reafficher(req, resp, erreurs);
    }

    private void reafficher(HttpServletRequest req, HttpServletResponse resp, Map<String, String> erreurs)
            throws ServletException, IOException {
        Map<String, String> valeurs = new LinkedHashMap<>();
        for (String champ : CHAMPS_REAFFICHES) {
            String brut = req.getParameter(champ);
            valeurs.put(champ, brut == null ? "" : brut.trim());
        }
        req.setAttribute("valeurs", valeurs);
        req.setAttribute("erreurs", erreurs);
        render(req, resp, VUE);
    }

    /** Mot de passe tel que saisi (les espaces comptent) ; vide devient {@code null}. */
    private static String motDePasse(String brut) {
        return brut == null || brut.isEmpty() ? null : brut;
    }
}
