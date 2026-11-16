package com.assurflow.controller.agent;

import com.assurflow.controller.BaseServlet;
import com.assurflow.dao.ContratDao;
import com.assurflow.dao.PaiementDao;
import com.assurflow.dao.SinistreDao;
import com.assurflow.dao.TypeAssuranceDao;
import com.assurflow.model.Contrat;
import com.assurflow.model.Garantie;
import com.assurflow.model.StatutContrat;
import com.assurflow.service.ContratService;
import com.assurflow.service.RegleMetierException;
import com.assurflow.service.dto.ContratFiltre;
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
import java.util.StringJoiner;

/**
 * Contrats côté agent (et admin, qui a accès à {@code /agent/*}) :
 * {@code /agent/contrats}, la recherche paginée, {@code /agent/contrats/{id}}, la fiche
 * d'un contrat, et {@code POST /agent/contrats/{id}/{action}}, ses changements de statut.
 *
 * <p>Paramètres de la liste, tous facultatifs et conservés dans l'URL :
 * {@code q} (numéro de contrat, numéro client, nom ou prénom), {@code type}
 * (identifiant du type), {@code statut}, {@code du} et {@code au} (date de début,
 * {@code AAAA-MM-JJ}), {@code page} (à partir de 0). Une valeur illisible est ignorée.
 */
@WebServlet("/agent/contrats/*")
public class ContratsServlet extends BaseServlet {

    private static final String VUE_LISTE = "agent/contrats";
    private static final String VUE_FICHE = "agent/contrat";

    /** Format des dates affichées ; les JSP l'utilisent par {@code ${date.format(formatDate)}}. */
    static final DateTimeFormatter FORMAT_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** Actions de changement de statut et leur message de réussite. */
    static final Map<String, String> ACTIONS = Map.of(
            "activer", "Le contrat a été validé ; ses échéances ont été créées.",
            "refuser", "La demande a été refusée.",
            "suspendre", "Le contrat a été suspendu.",
            "reactiver", "Le contrat a été réactivé.",
            "resilier", "Le contrat a été résilié ; ses échéances non payées ont été annulées.");

    private final ContratService contratService = new ContratService();
    private final ContratDao contratDao = new ContratDao();
    private final TypeAssuranceDao typeAssuranceDao = new TypeAssuranceDao();
    private final PaiementDao paiementDao = new PaiementDao();
    private final SinistreDao sinistreDao = new SinistreDao();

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
     * {@code POST /agent/contrats/{id}/{action}} : changement de statut ({@code activer},
     * {@code refuser}, {@code suspendre}, {@code reactiver}, {@code resilier}), paramètre
     * {@code motif} pour les trois actions qui l'exigent. Les règles sont vérifiées par
     * {@code ContratService} : une transition interdite (même par un POST forgé) affiche
     * son message sans rien modifier. Retour sur la fiche dans tous les cas.
     */
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        List<String> segments = segments(req);
        Long id = segments.size() == 2 ? Params.entier(segments.get(0)) : null;
        String action = segments.size() == 2 ? segments.get(1) : "";
        if (id == null || !ACTIONS.containsKey(action)) {
            notFound(resp);
            return;
        }
        Long agentId = utilisateurCourant(req).id();
        String motif = req.getParameter("motif");
        try {
            switch (action) {
                case "activer" -> contratService.activer(id, agentId);
                case "refuser" -> contratService.refuser(id, agentId, motif);
                case "suspendre" -> contratService.suspendre(id, agentId, motif);
                case "reactiver" -> contratService.reactiver(id, agentId);
                default -> contratService.resilier(id, agentId, motif);
            }
            flash(req, "success", ACTIONS.get(action));
        } catch (RegleMetierException e) {
            flash(req, "danger", e.getMessage());
        }
        redirect(req, resp, "/agent/contrats/" + id);
    }

    /**
     * {@code /agent/contrats/{id}} : fiche complète du contrat. Tout est chargé ici
     * (contrat, garanties, échéances, sinistres, renouvellement) : la JSP ne fait
     * aucune requête. Un identifiant inexistant ou illisible donne 404.
     */
    private void afficherFiche(HttpServletRequest req, HttpServletResponse resp, Long id)
            throws ServletException, IOException {
        Optional<Contrat> contrat = contratDao.findFiche(id);
        if (contrat.isEmpty()) {
            notFound(resp);
            return;
        }
        List<Garantie> garanties = contrat.get().getGaranties().stream()
                .sorted(Comparator.comparing(Garantie::getNom))
                .toList();
        req.setAttribute("contrat", contrat.get());
        req.setAttribute("garanties", garanties);
        req.setAttribute("echeances", paiementDao.findByContrat(id));
        req.setAttribute("sinistres", sinistreDao.findByContrat(id));
        req.setAttribute("renouvellement", contratDao.findRenouvellement(id).orElse(null));
        req.setAttribute("formatDate", FORMAT_DATE);
        render(req, resp, VUE_FICHE);
    }

    /** {@code /agent/contrats} : filtres, tableau des contrats et pagination. */
    private void afficherListe(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        Map<String, String> valeurs = valeursFiltres(req);
        ContratFiltre filtre = new ContratFiltre(
                valeurs.get("q"),
                Params.entier(valeurs.get("type")),
                statut(valeurs.get("statut")),
                Params.date(valeurs.get("du")),
                Params.date(valeurs.get("au")));
        int numero = Params.page(req.getParameter("page"));

        List<Contrat> contrats = contratDao.rechercher(filtre, numero, Page.TAILLE);
        Page<Contrat> page = new Page<>(contrats, numero, Page.TAILLE, contratDao.compter(filtre));

        req.setAttribute("page", page);
        req.setAttribute("valeurs", valeurs);
        req.setAttribute("filtresUrl", parametresUrl(valeurs));
        req.setAttribute("types", typeAssuranceDao.findAll());
        req.setAttribute("statuts", StatutContrat.values());
        req.setAttribute("formatDate", FORMAT_DATE);
        render(req, resp, VUE_LISTE);
    }

    /**
     * Filtres lisibles de la requête, pour le formulaire et l'URL de pagination.
     * Un statut inconnu est retiré, pour ne pas le réafficher ni le transmettre.
     */
    private static Map<String, String> valeursFiltres(HttpServletRequest req) {
        Map<String, String> valeurs = new LinkedHashMap<>();
        for (String champ : List.of("q", "type", "statut", "du", "au")) {
            String texte = Params.texte(req.getParameter(champ));
            valeurs.put(champ, texte == null ? "" : texte);
        }
        if (statut(valeurs.get("statut")) == null) {
            valeurs.put("statut", "");
        }
        return valeurs;
    }

    /** Statut saisi ({@code ACTIF}…), ou {@code null} si absent ou inconnu (jamais d'erreur 500). */
    static StatutContrat statut(String brut) {
        String texte = Params.texte(brut);
        if (texte == null) {
            return null;
        }
        try {
            return StatutContrat.valueOf(texte);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * Partie {@code ?q=…&statut=…} de l'URL qui conserve les filtres renseignés, valeurs
     * encodées ; vide sans filtre. Sert de base aux liens de pagination.
     */
    static String parametresUrl(Map<String, String> valeurs) {
        StringJoiner parametres = new StringJoiner("&", "?", "");
        parametres.setEmptyValue("");
        valeurs.forEach((champ, valeur) -> {
            if (valeur != null && !valeur.isEmpty()) {
                parametres.add(champ + "=" + URLEncoder.encode(valeur, StandardCharsets.UTF_8));
            }
        });
        return parametres.toString();
    }
}
