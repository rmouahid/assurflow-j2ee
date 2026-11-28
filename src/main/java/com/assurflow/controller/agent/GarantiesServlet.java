package com.assurflow.controller.agent;

import com.assurflow.controller.BaseServlet;
import com.assurflow.model.Garantie;
import com.assurflow.service.GarantieService;
import com.assurflow.service.RegleMetierException;
import com.assurflow.service.dto.GarantieDemande;
import com.assurflow.util.Params;
import com.assurflow.validation.GarantieValidator;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Catalogue des garanties côté agent :
 * <ul>
 *     <li>{@code /agent/garanties} : la liste ;</li>
 *     <li>{@code /agent/garanties/nouveau} : le formulaire de création ;</li>
 *     <li>{@code /agent/garanties/{id}/modifier} : le formulaire de modification (le code reste fixe) ;</li>
 *     <li>{@code POST /agent/garanties/{id}/supprimer} : supprime la garantie, ou la désactive si un
 *         contrat l'utilise ;</li>
 *     <li>{@code POST /agent/garanties/{id}/reactiver} : la propose de nouveau à la souscription.</li>
 * </ul>
 */
@WebServlet("/agent/garanties/*")
public class GarantiesServlet extends BaseServlet {

    private static final String VUE_LISTE = "agent/garanties";
    private static final String VUE_FORMULAIRE = "agent/garantie-form";
    private static final String NOUVEAU = "nouveau";
    private static final String MODIFIER = "modifier";
    private static final String LISTE = "/agent/garanties";

    /** Clé de l'erreur qui concerne le formulaire entier et non un champ. */
    static final String ERREUR_FORMULAIRE = "formulaire";

    private final GarantieService garantieService = new GarantieService();
    private final GarantieValidator validator = new GarantieValidator();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        List<String> segments = segments(req);
        if (segments.isEmpty()) {
            req.setAttribute("garanties", garantieService.lister());
            render(req, resp, VUE_LISTE);
        } else if (segments.equals(List.of(NOUVEAU))) {
            afficherFormulaire(req, resp, null, new LinkedHashMap<>(), new LinkedHashMap<>());
        } else if (segments.size() == 2 && segments.get(1).equals(MODIFIER)) {
            Optional<Garantie> garantie = trouver(segments.get(0));
            if (garantie.isEmpty()) {
                notFound(resp);
                return;
            }
            afficherFormulaire(req, resp, garantie.get(), valeurs(garantie.get()), new LinkedHashMap<>());
        } else {
            notFound(resp);
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        List<String> segments = segments(req);
        if (segments.equals(List.of(NOUVEAU))) {
            enregistrer(req, resp, null);
        } else if (segments.size() == 2) {
            Optional<Garantie> garantie = trouver(segments.get(0));
            if (garantie.isEmpty()) {
                notFound(resp);
                return;
            }
            switch (segments.get(1)) {
                case MODIFIER -> enregistrer(req, resp, garantie.get());
                case "supprimer" -> supprimer(req, resp, garantie.get());
                case "reactiver" -> reactiver(req, resp, garantie.get());
                default -> notFound(resp);
            }
        } else {
            notFound(resp);
        }
    }

    /** Création ({@code existante == null}) ou modification ; en cas d'erreur, réaffiche le formulaire. */
    private void enregistrer(HttpServletRequest req, HttpServletResponse resp, Garantie existante)
            throws ServletException, IOException {
        // Le code d'une garantie existante n'est jamais lu de la requête.
        String code = existante != null ? existante.getCode() : Params.texte(req.getParameter("code"));
        GarantieDemande demande = new GarantieDemande(
                code,
                Params.texte(req.getParameter("nom")),
                Params.texte(req.getParameter("description")),
                Params.montant(req.getParameter("plafond")),
                Params.montant(req.getParameter("franchise")),
                Params.montant(req.getParameter("tarifAnnuel")));

        Map<String, String> erreurs = validator.valider(demande);
        if (erreurs.isEmpty()) {
            try {
                if (existante == null) {
                    Garantie creee = garantieService.creer(demande);
                    flash(req, "success", "La garantie « " + creee.getNom() + " » a été créée.");
                } else {
                    garantieService.modifier(existante.getId(), demande);
                    flash(req, "success", "La garantie « " + demande.nom() + " » a été modifiée.");
                }
                redirect(req, resp, LISTE);
                return;
            } catch (RegleMetierException e) {
                erreurs.put(GarantieService.CODE_EXISTANT.equals(e.getMessage()) ? "code" : ERREUR_FORMULAIRE,
                        e.getMessage());
            }
        }
        Map<String, String> valeurs = new LinkedHashMap<>();
        for (String champ : List.of("code", "nom", "description", "plafond", "franchise", "tarifAnnuel")) {
            String brut = req.getParameter(champ);
            valeurs.put(champ, brut == null ? "" : brut.trim());
        }
        if (existante != null) {
            valeurs.put("code", existante.getCode());
        }
        afficherFormulaire(req, resp, existante, valeurs, erreurs);
    }

    private void supprimer(HttpServletRequest req, HttpServletResponse resp, Garantie garantie)
            throws IOException {
        try {
            if (garantieService.supprimerOuDesactiver(garantie.getId()) == GarantieService.Action.DESACTIVEE) {
                flash(req, "warning", "Garantie utilisée par des contrats : elle a été désactivée.");
            } else {
                flash(req, "success", "La garantie « " + garantie.getNom() + " » a été supprimée.");
            }
        } catch (RegleMetierException e) {
            flash(req, "danger", e.getMessage());
        }
        redirect(req, resp, LISTE);
    }

    private void reactiver(HttpServletRequest req, HttpServletResponse resp, Garantie garantie)
            throws IOException {
        try {
            garantieService.reactiver(garantie.getId());
            flash(req, "success", "La garantie « " + garantie.getNom() + " » est de nouveau proposée.");
        } catch (RegleMetierException e) {
            flash(req, "danger", e.getMessage());
        }
        redirect(req, resp, LISTE);
    }

    /** Garantie de l'identifiant du segment d'URL ; vide si illisible ou inconnue. */
    private Optional<Garantie> trouver(String segment) {
        return garantieService.trouver(Params.entier(segment));
    }

    private static Map<String, String> valeurs(Garantie g) {
        Map<String, String> valeurs = new LinkedHashMap<>();
        valeurs.put("code", g.getCode());
        valeurs.put("nom", g.getNom());
        valeurs.put("description", g.getDescription());
        valeurs.put("plafond", g.getPlafond().toPlainString());
        valeurs.put("franchise", g.getFranchise().toPlainString());
        valeurs.put("tarifAnnuel", g.getTarifAnnuel().toPlainString());
        return valeurs;
    }

    /** @param garantie garantie modifiée, ou {@code null} en création */
    private void afficherFormulaire(HttpServletRequest req, HttpServletResponse resp, Garantie garantie,
                                    Map<String, String> valeurs, Map<String, String> erreurs)
            throws ServletException, IOException {
        req.setAttribute("garantie", garantie);
        req.setAttribute("valeurs", valeurs);
        req.setAttribute("erreurs", erreurs);
        render(req, resp, VUE_FORMULAIRE);
    }
}
