package com.assurflow.controller.client;

import com.assurflow.controller.BaseServlet;
import com.assurflow.controller.UtilisateurSession;
import com.assurflow.dao.CommentaireSinistreDao;
import com.assurflow.dao.HistoriqueStatutSinistreDao;
import com.assurflow.dao.PieceRequiseDao;
import com.assurflow.dao.SinistreDao;
import com.assurflow.model.Contrat;
import com.assurflow.model.Garantie;
import com.assurflow.model.PieceJustificative;
import com.assurflow.model.PieceRequise;
import com.assurflow.model.Sinistre;
import com.assurflow.model.StatutSinistre;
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
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Sinistres du client :
 * <ul>
 * <li>{@code /client/sinistres} : ses sinistres, du plus récent au plus ancien ;</li>
 * <li>{@code /client/sinistres/{id}} : le suivi d'un de ses sinistres (chronologie, commentaires
 * visibles du client, pièces et ajout de pièces) ;</li>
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

    private static final String VUE_LISTE = "client/sinistres";
    private static final String VUE_DETAIL = "client/sinistre";
    private static final String VUE_FORMULAIRE = "client/sinistre-form";
    private static final String NOUVEAU = "nouveau";

    /** Nombre maximum de pièces sur un sinistre (même limite que le dépôt des pièces, #67). */
    static final int PIECES_MAX = 5;

    /** Formats des dates affichées ; les JSP les utilisent par {@code ${date.format(formatDate)}}. */
    static final DateTimeFormatter FORMAT_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    static final DateTimeFormatter FORMAT_DATE_HEURE = DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH:mm");

    /** Champs du formulaire, réaffichés tels que saisis. */
    static final List<String> CHAMPS =
            List.of("contrat", "garantie", "type", "dateSurvenance", "montantEstime", "description");

    /** Clé de l'erreur qui concerne le formulaire entier et non un champ. */
    static final String ERREUR_FORMULAIRE = "formulaire";

    private final SinistreValidator validator = new SinistreValidator();
    private final SinistreService sinistreService = new SinistreService();
    private final ContratService contratService = new ContratService();
    private final PieceRequiseDao pieceRequiseDao = new PieceRequiseDao();
    private final SinistreDao sinistreDao = new SinistreDao();
    private final HistoriqueStatutSinistreDao historiqueDao = new HistoriqueStatutSinistreDao();
    private final CommentaireSinistreDao commentaireDao = new CommentaireSinistreDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        Long clientId = clientId(req);
        List<String> segments = segments(req);
        if (clientId == null || segments.size() > 1) {
            notFound(resp);
        } else if (segments.isEmpty()) {
            afficherListe(req, resp, clientId);
        } else if (segments.get(0).equals(NOUVEAU)) {
            afficherFormulaire(req, resp, clientId, valeursSaisies(req), new LinkedHashMap<>());
        } else {
            afficherDetail(req, resp, clientId, Params.entier(segments.get(0)));
        }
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

    /** {@code /client/sinistres} : tableau des sinistres du client. */
    private void afficherListe(HttpServletRequest req, HttpServletResponse resp, Long clientId)
            throws ServletException, IOException {
        req.setAttribute("sinistres", sinistreDao.findByClientAvecContrat(clientId));
        req.setAttribute("formatDate", FORMAT_DATE);
        render(req, resp, VUE_LISTE);
    }

    /**
     * {@code /client/sinistres/{id}} : suivi d'un sinistre du client. Le sinistre d'un autre
     * client, ou un identifiant illisible, donne 404. Seuls les commentaires marqués visibles
     * du client sont chargés : un commentaire interne d'agent n'arrive jamais jusqu'à la page.
     */
    private void afficherDetail(HttpServletRequest req, HttpServletResponse resp, Long clientId, Long sinistreId)
            throws ServletException, IOException {
        Optional<Sinistre> trouve = duClient(sinistreDao.findDetail(sinistreId), clientId);
        if (trouve.isEmpty()) {
            notFound(resp);
            return;
        }
        Sinistre sinistre = trouve.get();
        List<PieceJustificative> pieces = sinistre.getPieces().stream()
                .sorted(Comparator.comparing(PieceJustificative::getDateDepot)
                        .thenComparing(PieceJustificative::getId))
                .toList();

        req.setAttribute("sinistre", sinistre);
        req.setAttribute("historique", historiqueDao.findBySinistre(sinistre.getId()));
        req.setAttribute("commentaires", commentaireDao.findBySinistre(sinistre.getId(), true));
        req.setAttribute("pieces", pieces);
        req.setAttribute("piecesRequises", pieceRequiseDao.findByType(sinistre.getTypeSinistre()));
        req.setAttribute("ajoutPossible", peutAjouterPieces(sinistre.getStatut(), pieces.size()));
        req.setAttribute("piecesRestantes", Math.max(0, PIECES_MAX - pieces.size()));
        req.setAttribute("formatDate", FORMAT_DATE);
        req.setAttribute("formatDateHeure", FORMAT_DATE_HEURE);
        render(req, resp, VUE_DETAIL);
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

    /** Les POST ne sont acceptés que sur {@code /client/sinistres/nouveau}. */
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

    /**
     * Le sinistre trouvé, seulement s'il porte sur un contrat du client {@code clientId} ;
     * vide sinon, exactement comme s'il n'existait pas.
     */
    static Optional<Sinistre> duClient(Optional<Sinistre> sinistre, Long clientId) {
        if (clientId == null) {
            return Optional.empty();
        }
        return sinistre.filter(s -> clientId.equals(s.getContrat().getClient().getId()));
    }

    /** Vrai tant que le dossier n'est pas décidé et qu'il reste de la place pour une pièce. */
    static boolean peutAjouterPieces(StatutSinistre statut, int nbPieces) {
        return (statut == StatutSinistre.DECLARE || statut == StatutSinistre.EN_ANALYSE)
                && nbPieces < PIECES_MAX;
    }
}
