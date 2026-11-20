package com.assurflow.controller.client;

import com.assurflow.controller.BaseServlet;
import com.assurflow.controller.UtilisateurSession;
import com.assurflow.dao.PieceRequiseDao;
import com.assurflow.model.Contrat;
import com.assurflow.model.Garantie;
import com.assurflow.model.PieceRequise;
import com.assurflow.model.Sinistre;
import com.assurflow.model.TypeSinistre;
import com.assurflow.service.ContratService;
import com.assurflow.service.RegleMetierException;
import com.assurflow.service.SinistreService;
import com.assurflow.service.dto.SinistreDemande;
import com.assurflow.util.Params;
import com.assurflow.validation.SinistreValidator;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Sinistres du client :
 * <ul>
 *     <li>{@code /client/sinistres/nouveau} : déclaration d'un sinistre. Le GET accepte les
 *         valeurs déjà saisies en paramètres ({@code ?contrat=}, {@code ?type=}…) : changer de
 *         contrat recharge ses garanties, changer de type recharge les documents à fournir,
 *         sans perdre le reste de la saisie. Le POST envoie la déclaration.</li>
 * </ul>
 *
 * <p>Le client est toujours celui de la session : un contrat d'un autre client passé dans
 * la requête est ignoré à l'affichage et refusé par {@link SinistreService} à l'envoi.
 */
@WebServlet("/client/sinistres/*")
public class SinistresClientServlet extends BaseServlet {

    private static final String VUE_FORMULAIRE = "client/sinistre-form";
    private static final String NOUVEAU = "nouveau";

    /** Champs du formulaire, réaffichés tels que saisis. */
    static final List<String> CHAMPS =
            List.of("contrat", "garantie", "type", "dateSurvenance", "montantEstime", "description");

    /** Clé de l'erreur qui concerne le formulaire entier et non un champ. */
    static final String ERREUR_FORMULAIRE = "formulaire";

    private final SinistreValidator validator = new SinistreValidator();
    private final SinistreService sinistreService = new SinistreService();
    private final ContratService contratService = new ContratService();
    private final PieceRequiseDao pieceRequiseDao = new PieceRequiseDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        Long clientId = clientId(req);
        if (clientId == null || !estNouveau(req)) {
            notFound(resp);
            return;
        }
        afficherFormulaire(req, resp, clientId, valeursSaisies(req), new LinkedHashMap<>());
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        Long clientId = clientId(req);
        if (clientId == null || !estNouveau(req)) {
            notFound(resp);
            return;
        }
        Map<String, String> valeurs = valeursSaisies(req);
        SinistreDemande demande = new SinistreDemande(
                Params.entier(valeurs.get("contrat")),
                Params.entier(valeurs.get("garantie")),
                type(valeurs.get("type")),
                Params.date(valeurs.get("dateSurvenance")),
                Params.montant(valeurs.get("montantEstime")),
                valeurs.get("description"));

        Map<String, String> erreurs = validator.valider(demande);
        if (demande.contratId() == null) {
            erreurs.put("contrat", "Choisissez le contrat concerné.");
        }
        if (demande.garantieId() == null) {
            erreurs.put("garantie", "Choisissez la garantie concernée.");
        }
        if (erreurs.isEmpty()) {
            try {
                Sinistre sinistre = sinistreService.declarer(clientId, demande);
                flash(req, "success", "Sinistre " + sinistre.getNumero()
                        + " déclaré. Ajoutez maintenant vos pièces justificatives.");
                redirect(req, resp, "/client/sinistres/" + sinistre.getId());
                return;
            } catch (RegleMetierException e) {
                erreurs.put(ERREUR_FORMULAIRE, e.getMessage());
            }
        }
        afficherFormulaire(req, resp, clientId, valeurs, erreurs);
    }

    /**
     * Affiche le formulaire : contrats actifs du client, garanties du contrat choisi (s'il est
     * bien à lui) et documents à fournir pour le type choisi.
     */
    private void afficherFormulaire(HttpServletRequest req, HttpServletResponse resp, Long clientId,
                                    Map<String, String> valeurs, Map<String, String> erreurs)
            throws ServletException, IOException {
        List<Contrat> contrats = sinistreService.contratsDeclarables(clientId);
        Long contratId = Params.entier(valeurs.get("contrat"));
        // un contrat qui n'est pas parmi les contrats actifs du client n'est jamais affiché
        Optional<Contrat> contrat = contrats.stream()
                .filter(c -> c.getId().equals(contratId))
                .findFirst()
                .flatMap(c -> contratService.contratDuClient(c.getId(), clientId));
        if (contrat.isEmpty() && contrats.size() == 1) {
            contrat = contratService.contratDuClient(contrats.get(0).getId(), clientId);
        }
        if (contrat.isEmpty()) {
            valeurs.put("contrat", "");
        } else {
            valeurs.put("contrat", String.valueOf(contrat.get().getId()));
        }
        List<Garantie> garanties = contrat
                .map(c -> c.getGaranties().stream().sorted(Comparator.comparing(Garantie::getNom)).toList())
                .orElse(List.of());

        TypeSinistre type = type(valeurs.get("type"));
        List<PieceRequise> pieces = type == null ? List.of() : pieceRequiseDao.findByType(type);

        req.setAttribute("contrats", contrats);
        req.setAttribute("contratChoisi", contrat.orElse(null));
        req.setAttribute("garanties", garanties);
        req.setAttribute("types", TypeSinistre.values());
        req.setAttribute("typeChoisi", type);
        req.setAttribute("piecesRequises", pieces);
        req.setAttribute("valeurs", valeurs);
        req.setAttribute("erreurs", erreurs);
        req.setAttribute("aujourdhui", LocalDate.now().toString());
        render(req, resp, VUE_FORMULAIRE);
    }

    /** Seul {@code /client/sinistres/nouveau} est servi par cette tâche. */
    private boolean estNouveau(HttpServletRequest req) {
        return segments(req).equals(List.of(NOUVEAU));
    }

    /** Client de la session ; {@code null} si l'utilisateur n'a pas de profil client. */
    private Long clientId(HttpServletRequest req) {
        UtilisateurSession connecte = utilisateurCourant(req);
        return connecte == null ? null : connecte.clientId();
    }

    /** Valeurs saisies de chaque champ, sans espaces autour ; {@code ""} si absente. */
    static Map<String, String> valeursSaisies(HttpServletRequest req) {
        Map<String, String> valeurs = new LinkedHashMap<>();
        for (String champ : CHAMPS) {
            String brut = req.getParameter(champ);
            valeurs.put(champ, brut == null ? "" : brut.trim());
        }
        return valeurs;
    }

    /** Type de sinistre saisi ({@code VOL}…), ou {@code null} s'il est absent ou inconnu. */
    static TypeSinistre type(String brut) {
        String texte = Params.texte(brut);
        if (texte == null) {
            return null;
        }
        try {
            return TypeSinistre.valueOf(texte);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
