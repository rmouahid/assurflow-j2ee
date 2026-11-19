package com.assurflow.controller.agent;

import com.assurflow.controller.BaseServlet;
import com.assurflow.controller.UtilisateurSession;
import com.assurflow.dao.SinistreDao;
import com.assurflow.model.Sinistre;
import com.assurflow.model.StatutSinistre;
import com.assurflow.model.TypeSinistre;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Sinistres côté agent (et admin, qui a accès à {@code /agent/*}) : la liste
 * {@code /agent/sinistres} avec les filtres {@code q}, {@code statut}, {@code type},
 * {@code mes} (mes dossiers) et la pagination.
 */
@WebServlet("/agent/sinistres/*")
public class SinistresServlet extends BaseServlet {

    private static final String VUE_LISTE = "agent/sinistres";
    private static final DateTimeFormatter FORMAT_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final SinistreDao sinistreDao = new SinistreDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        // la fiche de traitement d'un sinistre arrive avec une autre tâche
        if (!segments(req).isEmpty()) {
            notFound(resp);
            return;
        }
        afficherListe(req, resp);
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
