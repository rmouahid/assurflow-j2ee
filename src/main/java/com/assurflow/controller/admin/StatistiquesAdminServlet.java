package com.assurflow.controller.admin;

import com.assurflow.controller.BaseServlet;
import com.assurflow.controller.agent.StatistiquesServlet;
import com.assurflow.service.RegleMetierException;
import com.assurflow.service.StatistiqueService;
import com.assurflow.service.dto.TableauAdmin;
import com.assurflow.util.Params;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Statistiques globales de l'administrateur : {@code /admin/statistiques?du=…&au=…}, les 12
 * derniers mois par défaut. Réservé aux administrateurs par {@code ControleAcces} (un agent
 * reçoit 403).
 *
 * <p>La page reprend l'activité de l'agent (même fragment JSP, même JSON des graphiques que
 * {@link StatistiquesServlet}) et y ajoute les finances, la courbe des revenus et les
 * indicateurs de performance.
 */
@WebServlet("/admin/statistiques")
public class StatistiquesAdminServlet extends BaseServlet {

    private static final String VUE = "admin/statistiques";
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

        TableauAdmin tableau = null;
        if (du == null || au == null) {
            req.setAttribute("erreur", StatistiquesServlet.DATE_INVALIDE);
        } else {
            try {
                tableau = statistiqueService.tableauAdmin(du, au);
            } catch (RegleMetierException e) {
                req.setAttribute("erreur", e.getMessage());
            }
        }
        if (tableau == null) {
            // période refusée : on affiche quand même les 12 derniers mois, comme pour l'agent
            tableau = statistiqueService.tableauAdmin(StatistiqueService.debutParDefaut(aujourdhui), aujourdhui);
        }

        Map<String, String> valeurs = new LinkedHashMap<>();
        valeurs.put("du", duSaisi == null ? tableau.activite().du().toString() : duSaisi);
        valeurs.put("au", auSaisi == null ? tableau.activite().au().toString() : auSaisi);

        // « tableau » est lu par le fragment des graphiques d'activité, commun avec la page de l'agent
        req.setAttribute("tableau", tableau.activite());
        req.setAttribute("admin", tableau);
        req.setAttribute("taux", taux(tableau));
        req.setAttribute("valeurs", valeurs);
        req.setAttribute("donneesJson", StatistiquesServlet.json(donneesGraphiques(tableau)));
        req.setAttribute("formatDate", FORMAT_DATE);
        render(req, resp, VUE);
    }

    /** Données des graphiques de l'agent, plus la courbe {@code revenusParMois}. */
    static Map<String, Object> donneesGraphiques(TableauAdmin tableau) {
        Map<String, Object> donnees = new LinkedHashMap<>(StatistiquesServlet.donneesGraphiques(tableau.activite()));
        donnees.put("revenusParMois", StatistiquesServlet.parMois(tableau.revenusParMois()));
        return donnees;
    }

    /** Les taux de la rangée « Performance », dans l'ordre d'affichage ({@code null} = « — »). */
    static Map<String, BigDecimal> taux(TableauAdmin tableau) {
        Map<String, BigDecimal> taux = new LinkedHashMap<>();
        taux.put("Sinistralité", tableau.tauxSinistralite());
        taux.put("Sinistres refusés", tableau.tauxRefus());
        taux.put("Contrats renouvelés", tableau.tauxRenouvellement());
        taux.put("Échéances en retard", tableau.tauxEcheancesEnRetard());
        return taux;
    }
}
