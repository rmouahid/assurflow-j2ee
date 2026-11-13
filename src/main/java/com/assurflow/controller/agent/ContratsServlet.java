package com.assurflow.controller.agent;

import com.assurflow.controller.BaseServlet;
import com.assurflow.dao.ContratDao;
import com.assurflow.dao.TypeAssuranceDao;
import com.assurflow.model.Contrat;
import com.assurflow.model.StatutContrat;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

/**
 * Contrats côté agent (et admin, qui a accès à {@code /agent/*}).
 * Pour l'instant : {@code /agent/contrats}, la recherche paginée.
 *
 * <p>Paramètres de la liste, tous facultatifs et conservés dans l'URL :
 * {@code q} (numéro de contrat, numéro client, nom ou prénom), {@code type}
 * (identifiant du type), {@code statut}, {@code du} et {@code au} (date de début,
 * {@code AAAA-MM-JJ}), {@code page} (à partir de 0). Une valeur illisible est ignorée.
 */
@WebServlet("/agent/contrats/*")
public class ContratsServlet extends BaseServlet {

    private static final String VUE_LISTE = "agent/contrats";

    /** Format des dates affichées ; les JSP l'utilisent par {@code ${date.format(formatDate)}}. */
    static final DateTimeFormatter FORMAT_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final ContratDao contratDao = new ContratDao();
    private final TypeAssuranceDao typeAssuranceDao = new TypeAssuranceDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        if (!segments(req).isEmpty()) {
            notFound(resp);
            return;
        }
        afficherListe(req, resp);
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
