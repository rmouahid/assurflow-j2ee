package com.assurflow.controller.admin;

import com.assurflow.controller.BaseServlet;
import com.assurflow.dao.UtilisateurDao;
import com.assurflow.model.Role;
import com.assurflow.model.Utilisateur;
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
 * Gestion des utilisateurs par l'administrateur. Pour l'instant, seulement la liste
 * {@code /admin/utilisateurs} avec la recherche, les filtres {@code q}, {@code role},
 * {@code actif} et la pagination.
 */
@WebServlet("/admin/utilisateurs/*")
public class UtilisateursServlet extends BaseServlet {

    private static final String VUE_LISTE = "admin/utilisateurs";
    private static final DateTimeFormatter FORMAT_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final UtilisateurDao utilisateurDao = new UtilisateurDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        // la fiche et la création arrivent avec les tâches suivantes
        if (!segments(req).isEmpty()) {
            notFound(resp);
            return;
        }
        afficherListe(req, resp);
    }

    private void afficherListe(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        String q = Params.texte(req.getParameter("q"));
        Role role = role(req.getParameter("role"));
        Boolean actif = actif(req.getParameter("actif"));
        int numero = Params.page(req.getParameter("page"));

        List<Utilisateur> utilisateurs = utilisateurDao.rechercher(q, role, actif, numero, Page.TAILLE);
        long total = utilisateurDao.compter(q, role, actif);
        Page<Utilisateur> page = new Page<>(utilisateurs, numero, Page.TAILLE, total);

        // ce qui est réaffiché dans le formulaire et gardé dans les liens de pagination
        Map<String, String> valeurs = new LinkedHashMap<>();
        valeurs.put("q", q == null ? "" : q);
        valeurs.put("role", role == null ? "" : role.name());
        valeurs.put("actif", actif == null ? "" : actif.toString());

        req.setAttribute("page", page);
        req.setAttribute("valeurs", valeurs);
        req.setAttribute("filtresUrl", filtresUrl(valeurs));
        req.setAttribute("roles", Role.values());
        req.setAttribute("formatDate", FORMAT_DATE);
        render(req, resp, VUE_LISTE);
    }

    /** Rôle choisi dans le filtre, ou {@code null} s'il est absent ou inconnu. */
    static Role role(String brut) {
        String texte = Params.texte(brut);
        if (texte == null) {
            return null;
        }
        try {
            return Role.valueOf(texte);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** {@code true} ou {@code false} selon le filtre « état », {@code null} pour tous. */
    static Boolean actif(String brut) {
        String texte = Params.texte(brut);
        if ("true".equals(texte)) {
            return true;
        }
        if ("false".equals(texte)) {
            return false;
        }
        return null;
    }

    /** {@code ?q=…&role=…} avec les filtres renseignés, encodés ; vide s'il n'y en a pas. */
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
