package com.assurflow.controller.agent;

import com.assurflow.controller.BaseServlet;
import com.assurflow.dao.dto.PointMensuel;
import com.assurflow.model.StatutContrat;
import com.assurflow.model.StatutSinistre;
import com.assurflow.model.TypeSinistre;
import com.assurflow.service.RegleMetierException;
import com.assurflow.service.StatistiqueService;
import com.assurflow.service.dto.TableauAgent;
import com.assurflow.util.Params;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * Tableau de bord statistique de l'agent (et de l'admin, qui a accès à {@code /agent/*}) :
 * {@code /agent/statistiques?du=…&au=…}, les 12 derniers mois par défaut.
 *
 * <p>Les chiffres clés sont écrits en HTML par la JSP. Les données des graphiques passent au
 * JavaScript sous forme d'un JSON fabriqué ici avec Jackson et posé tel quel dans
 * {@code <script type="application/json" id="donnees">} : la JSP ne concatène jamais de valeurs
 * dans du JavaScript.
 */
@WebServlet("/agent/statistiques")
public class StatistiquesServlet extends BaseServlet {

    private static final String VUE = "agent/statistiques";
    public static final String DATE_INVALIDE = "Date invalide.";

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final DateTimeFormatter FORMAT_MOIS = DateTimeFormatter.ofPattern("MMM yyyy", Locale.FRENCH);
    private static final DateTimeFormatter FORMAT_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final StatistiqueService statistiqueService = new StatistiqueService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        LocalDate aujourdhui = LocalDate.now();
        String duSaisi = Params.texte(req.getParameter("du"));
        String auSaisi = Params.texte(req.getParameter("au"));
        LocalDate du = duSaisi == null ? StatistiqueService.debutParDefaut(aujourdhui) : Params.date(duSaisi);
        LocalDate au = auSaisi == null ? aujourdhui : Params.date(auSaisi);

        TableauAgent tableau = null;
        if (du == null || au == null) {
            req.setAttribute("erreur", DATE_INVALIDE);
        } else {
            try {
                tableau = statistiqueService.tableauAgent(du, au);
            } catch (RegleMetierException e) {
                req.setAttribute("erreur", e.getMessage());
            }
        }
        if (tableau == null) {
            // période refusée : on affiche quand même les 12 derniers mois
            tableau = statistiqueService.tableauAgent(StatistiqueService.debutParDefaut(aujourdhui), aujourdhui);
        }

        // les dates saisies sont réaffichées telles quelles, pour pouvoir les corriger
        Map<String, String> valeurs = new LinkedHashMap<>();
        valeurs.put("du", duSaisi == null ? tableau.du().toString() : duSaisi);
        valeurs.put("au", auSaisi == null ? tableau.au().toString() : auSaisi);

        req.setAttribute("tableau", tableau);
        req.setAttribute("valeurs", valeurs);
        req.setAttribute("donneesJson", json(donneesGraphiques(tableau)));
        req.setAttribute("formatDate", FORMAT_DATE);
        render(req, resp, VUE);
    }

    /**
     * Données des cinq graphiques. Chacun a ses {@code labels} (déjà en français) et ses
     * {@code valeurs}, dans le même ordre.
     */
    public static Map<String, Object> donneesGraphiques(TableauAgent tableau) {
        Map<String, Object> donnees = new LinkedHashMap<>();
        donnees.put("contratsParStatut", depuis(tableau.contratsParStatut(), StatistiquesServlet::libelleContrat));
        donnees.put("contratsParMois", parMois(tableau.contratsParMois()));
        donnees.put("sinistresParStatut", depuis(tableau.sinistresParStatut(), StatistiquesServlet::libelleSinistre));
        donnees.put("sinistresParType", depuis(tableau.sinistresParType(), TypeSinistre::libelle));
        donnees.put("clientsParType", depuis(tableau.clientsParType(), nom -> nom));
        return donnees;
    }

    /**
     * JSON à poser dans la balise {@code <script type="application/json">}. Les chevrons ouvrants
     * sont remplacés par leur échappement unicode : un nom de type d'assurance qui contiendrait
     * une balise fermante ne peut donc pas sortir du script, et {@code JSON.parse} rend le texte
     * d'origine.
     */
    public static String json(Object donnees) {
        try {
            return JSON.writeValueAsString(donnees).replace("<", "\\u003c");
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Données des graphiques impossibles à écrire en JSON", e);
        }
    }

    static String libelleContrat(StatutContrat statut) {
        return switch (statut) {
            case EN_ATTENTE -> "En attente";
            case ACTIF -> "Actif";
            case SUSPENDU -> "Suspendu";
            case EXPIRE -> "Expiré";
            case RESILIE -> "Résilié";
        };
    }

    static String libelleSinistre(StatutSinistre statut) {
        return switch (statut) {
            case DECLARE -> "Déclaré";
            case EN_ANALYSE -> "En analyse";
            case ACCEPTE -> "Accepté";
            case REFUSE -> "Refusé";
            case INDEMNISE -> "Indemnisé";
        };
    }

    private static <K> Map<String, Object> depuis(Map<K, ? extends Number> valeurs, Function<K, String> libelle) {
        List<String> labels = new ArrayList<>();
        List<Number> nombres = new ArrayList<>();
        valeurs.forEach((cle, nombre) -> {
            labels.add(libelle.apply(cle));
            nombres.add(nombre);
        });
        return serie(labels, nombres);
    }

    /** Série d'une courbe mensuelle : les mois en français (« janv. 2026 ») et leurs valeurs. */
    public static Map<String, Object> parMois(List<PointMensuel> points) {
        List<String> labels = new ArrayList<>();
        List<Number> nombres = new ArrayList<>();
        for (PointMensuel point : points) {
            labels.add(point.mois().format(FORMAT_MOIS));
            nombres.add(point.valeur());
        }
        return serie(labels, nombres);
    }

    private static Map<String, Object> serie(List<String> labels, List<Number> valeurs) {
        Map<String, Object> serie = new LinkedHashMap<>();
        serie.put("labels", labels);
        serie.put("valeurs", valeurs);
        return serie;
    }
}
