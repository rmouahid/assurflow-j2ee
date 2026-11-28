package com.assurflow.controller.agent;

import com.assurflow.controller.BaseServlet;
import com.assurflow.controller.UtilisateurSession;
import com.assurflow.dao.CommentaireSinistreDao;
import com.assurflow.dao.HistoriqueStatutSinistreDao;
import com.assurflow.dao.PieceRequiseDao;
import com.assurflow.dao.SinistreDao;
import com.assurflow.model.Garantie;
import com.assurflow.model.PieceJustificative;
import com.assurflow.model.Sinistre;
import com.assurflow.model.StatutSinistre;
import com.assurflow.model.TypeSinistre;
import com.assurflow.service.RegleMetierException;
import com.assurflow.service.SinistreService;
import com.assurflow.util.Page;
import com.assurflow.util.Params;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Sinistres côté agent (et admin, qui a accès à {@code /agent/*}) :
 * <ul>
 * <li>{@code /agent/sinistres} : la liste, avec les filtres {@code q}, {@code statut}, {@code type},
 * {@code mes} (mes dossiers) et la pagination ;</li>
 * <li>{@code /agent/sinistres/{id}} : la fiche de traitement ;</li>
 * <li>POST {@code /agent/sinistres/{id}/prendre}, {@code accepter}, {@code refuser}, {@code indemniser}
 * et {@code commenter} : les actions de la fiche, qui reviennent toujours sur la fiche avec un message.
 * Les règles (transitions, motif, plafond) sont vérifiées par {@link SinistreService}.</li>
 * </ul>
 */
@WebServlet("/agent/sinistres/*")
public class SinistresServlet extends BaseServlet {

    private static final String VUE_LISTE = "agent/sinistres";
    private static final DateTimeFormatter FORMAT_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final String VUE_FICHE = "agent/sinistre";
    private static final DateTimeFormatter FORMAT_DATE_HEURE = DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH:mm");

    static final String PRENDRE = "prendre";
    static final String ACCEPTER = "accepter";
    static final String REFUSER = "refuser";
    static final String INDEMNISER = "indemniser";
    static final String COMMENTER = "commenter";
    /** Actions acceptées en POST ; commenter est possible quel que soit le statut. */
    static final Set<String> ACTIONS = Set.of(PRENDRE, ACCEPTER, REFUSER, INDEMNISER, COMMENTER);

    private final SinistreDao sinistreDao = new SinistreDao();
    private final SinistreService sinistreService = new SinistreService();
    private final HistoriqueStatutSinistreDao historiqueDao = new HistoriqueStatutSinistreDao();
    private final CommentaireSinistreDao commentaireDao = new CommentaireSinistreDao();
    private final PieceRequiseDao pieceRequiseDao = new PieceRequiseDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        List<String> segments = segments(req);
        if (segments.isEmpty()) {
            afficherListe(req, resp);
        } else if (segments.size() == 1) {
            afficherFiche(req, resp, Params.entier(segments.get(0)));
        } else {
            notFound(resp);
        }
    }

    /**
     * Actions de la fiche : {@code POST /agent/sinistres/{id}/{action}}. Si une règle n'est pas
     * respectée (transition impossible, motif manquant, montant trop élevé…), on revient sur la
     * fiche avec le message du service et rien n'est modifié.
     */
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        List<String> segments = segments(req);
        Long id = segments.size() == 2 ? Params.entier(segments.get(0)) : null;
        if (id == null || !ACTIONS.contains(segments.get(1))) {
            notFound(resp);
            return;
        }
        UtilisateurSession connecte = utilisateurCourant(req);
        Long agentId = connecte == null ? null : connecte.id();
        try {
            flash(req, "success", executer(segments.get(1), id, agentId, req));
        } catch (RegleMetierException e) {
            flash(req, "danger", e.getMessage());
        }
        redirect(req, resp, "/agent/sinistres/" + id);
    }

    private void afficherListe(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        String q = Params.texte(req.getParameter("q"));
        StatutSinistre statut = valeurEnum(StatutSinistre.class, req.getParameter("statut"));
        TypeSinistre type = valeurEnum(TypeSinistre.class, req.getParameter("type"));
        boolean mesDossiers = "1".equals(req.getParameter("mes"));
        UtilisateurSession connecte = utilisateurCourant(req);
        Long agentId = connecte == null ? null : connecte.id();
        int numero = Params.page(req.getParameter("page"));

        List<Sinistre> sinistres = sinistreDao.rechercher(q, statut, type, mesDossiers, agentId,
                numero, Page.TAILLE);
        long total = sinistreDao.compter(q, statut, type, mesDossiers, agentId);
        Page<Sinistre> page = new Page<>(sinistres, numero, Page.TAILLE, total);

        // ce qui est réaffiché dans le formulaire et gardé dans les liens de pagination
        Map<String, String> valeurs = new LinkedHashMap<>();
        valeurs.put("q", q == null ? "" : q);
        valeurs.put("statut", statut == null ? "" : statut.name());
        valeurs.put("type", type == null ? "" : type.name());
        valeurs.put("mes", mesDossiers ? "1" : "");

        req.setAttribute("page", page);
        req.setAttribute("valeurs", valeurs);
        req.setAttribute("filtresUrl", filtresUrl(valeurs));
        req.setAttribute("statuts", StatutSinistre.values());
        req.setAttribute("types", TypeSinistre.values());
        req.setAttribute("formatDate", FORMAT_DATE);
        render(req, resp, VUE_LISTE);
    }

    /**
     * {@code /agent/sinistres/{id}} : fiche de traitement, avec tous les commentaires (les
     * internes compris) et les actions possibles dans le statut du sinistre.
     */
    private void afficherFiche(HttpServletRequest req, HttpServletResponse resp, Long id)
            throws ServletException, IOException {
        Optional<Sinistre> trouve = sinistreDao.findDetail(id);
        if (trouve.isEmpty()) {
            notFound(resp);
            return;
        }
        Sinistre sinistre = trouve.get();
        List<PieceJustificative> pieces = sinistre.getPieces().stream()
                .sorted(Comparator.comparing(PieceJustificative::getDateDepot)
                        .thenComparing(PieceJustificative::getId))
                .toList();
        Garantie garantie = sinistre.getGarantie();

        req.setAttribute("sinistre", sinistre);
        req.setAttribute("pieces", pieces);
        req.setAttribute("piecesRequises", pieceRequiseDao.findByType(sinistre.getTypeSinistre()));
        req.setAttribute("historique", historiqueDao.findBySinistre(id));
        req.setAttribute("commentaires", commentaireDao.findBySinistre(id, false));
        req.setAttribute("actions", actionsPossibles(sinistre.getStatut()));
        req.setAttribute("maxIndemnisation", garantie.getPlafond().subtract(garantie.getFranchise()));
        req.setAttribute("formatDate", FORMAT_DATE);
        req.setAttribute("formatDateHeure", FORMAT_DATE_HEURE);
        render(req, resp, VUE_FICHE);
    }

    /** Lance l'action demandée sur le sinistre et renvoie le message à afficher. */
    private String executer(String action, Long id, Long agentId, HttpServletRequest req) {
        return switch (action) {
            case PRENDRE -> {
                sinistreService.prendreEnCharge(id, agentId);
                yield "Vous traitez maintenant ce sinistre.";
            }
            case ACCEPTER -> {
                sinistreService.accepter(id, agentId);
                yield "Sinistre accepté. Il reste à saisir l'indemnisation.";
            }
            case REFUSER -> {
                sinistreService.refuser(id, agentId, req.getParameter("motif"));
                yield "Sinistre refusé. Le client verra le motif.";
            }
            case INDEMNISER -> {
                sinistreService.indemniser(id, agentId, Params.montant(req.getParameter("montant")));
                yield "Indemnisation enregistrée.";
            }
            case COMMENTER -> {
                boolean visible = "1".equals(req.getParameter("visibleClient"));
                sinistreService.commenter(id, agentId, req.getParameter("contenu"), visible);
                yield visible ? "Commentaire ajouté, le client le verra." : "Commentaire interne ajouté.";
            }
            default -> throw new IllegalArgumentException("Action inconnue : " + action);
        };
    }

    /**
     * Actions proposées sur la fiche dans le statut {@code statut}. C'est seulement pour
     * l'affichage des boutons : {@link SinistreService} revérifie chaque transition.
     */
    static Set<String> actionsPossibles(StatutSinistre statut) {
        return switch (statut) {
            case DECLARE -> Set.of(PRENDRE);
            case EN_ANALYSE -> Set.of(ACCEPTER, REFUSER);
            case ACCEPTE -> Set.of(INDEMNISER);
            case REFUSE, INDEMNISE -> Set.of();
        };
    }

    /** Valeur de l'enum choisie dans un filtre, ou {@code null} si absente ou inconnue. */
    static <E extends Enum<E>> E valeurEnum(Class<E> classe, String brut) {
        String texte = Params.texte(brut);
        if (texte == null) {
            return null;
        }
        try {
            return Enum.valueOf(classe, texte);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** {@code ?q=…&statut=…} avec les filtres renseignés, encodés ; vide s'il n'y en a pas. */
    static String filtresUrl(Map<String, String> valeurs) {
        StringBuilder url = new StringBuilder();
        for (Map.Entry<String, String> filtre : valeurs.entrySet()) {
            if (filtre.getValue() == null || filtre.getValue().isEmpty()) {
                continue;
            }
            url.append(url.length() == 0 ? '?' : '&')
                    .append(filtre.getKey())
                    .append('=')
                    .append(URLEncoder.encode(filtre.getValue(), StandardCharsets.UTF_8));
        }
        return url.toString();
    }
}
