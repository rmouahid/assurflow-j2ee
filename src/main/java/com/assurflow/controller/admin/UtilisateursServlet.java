package com.assurflow.controller.admin;

import com.assurflow.controller.BaseServlet;
import com.assurflow.dao.UtilisateurDao;
import com.assurflow.model.Role;
import com.assurflow.model.Utilisateur;
import com.assurflow.service.CompteService;
import com.assurflow.service.RegleMetierException;
import com.assurflow.service.dto.PersonnelDemande;
import com.assurflow.util.Page;
import com.assurflow.util.Params;
import com.assurflow.validation.PersonnelValidator;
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
 * Gestion des utilisateurs par l'administrateur : la liste {@code /admin/utilisateurs}
 * (recherche, filtres {@code q}, {@code role}, {@code actif} et pagination) et la création
 * d'un compte agent ou admin sur {@code /admin/utilisateurs/nouveau}.
 */
@WebServlet("/admin/utilisateurs/*")
public class UtilisateursServlet extends BaseServlet {

    private static final String VUE_LISTE = "admin/utilisateurs";
    private static final String VUE_FORMULAIRE = "admin/utilisateur-form";
    private static final DateTimeFormatter FORMAT_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** Rôles proposés à la création : jamais CLIENT, un client s'inscrit lui-même. */
    private static final List<Role> ROLES_PERSONNEL = List.of(Role.AGENT, Role.ADMIN);

    private final UtilisateurDao utilisateurDao = new UtilisateurDao();
    private final CompteService compteService = new CompteService();
    private final PersonnelValidator personnelValidator = new PersonnelValidator();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        List<String> segments = segments(req);
        if (segments.isEmpty()) {
            afficherListe(req, resp);
        } else if (segments.equals(List.of("nouveau"))) {
            afficherFormulaire(req, resp, new LinkedHashMap<>(), new LinkedHashMap<>());
        } else {
            // la fiche d'un compte arrive avec la tâche suivante
            notFound(resp);
        }
    }

    /** {@code POST /admin/utilisateurs/nouveau} : création d'un compte agent ou admin. */
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        if (!segments(req).equals(List.of("nouveau"))) {
            notFound(resp);
            return;
        }

        PersonnelDemande demande = new PersonnelDemande(
                Params.texte(req.getParameter("email")),
                Params.texte(req.getParameter("nom")),
                Params.texte(req.getParameter("prenom")),
                Params.texte(req.getParameter("telephone")),
                role(req.getParameter("role")),
                motDePasse(req.getParameter("motDePasse")));

        Map<String, String> erreurs = personnelValidator.valider(demande);
        if (!erreurs.containsKey("email") && compteService.emailExiste(demande.email())) {
            erreurs.put("email", CompteService.EMAIL_DEJA_UTILISE);
        }
        if (erreurs.isEmpty()) {
            try {
                compteService.creerPersonnel(demande);
                flash(req, "success", "Le compte a été créé.");
                redirect(req, resp, "/admin/utilisateurs");
                return;
            } catch (RegleMetierException e) {
                // e-mail pris entre-temps, ou rôle refusé par le service
                String champ = CompteService.ROLE_INVALIDE.equals(e.getMessage()) ? "role" : "email";
                erreurs.put(champ, e.getMessage());
            }
        }

        // on réaffiche ce qui a été saisi, sauf le mot de passe
        Map<String, String> valeurs = new LinkedHashMap<>();
        for (String champ : List.of("email", "nom", "prenom", "telephone", "role")) {
            String brut = req.getParameter(champ);
            valeurs.put(champ, brut == null ? "" : brut.trim());
        }
        afficherFormulaire(req, resp, valeurs, erreurs);
    }

    private void afficherFormulaire(HttpServletRequest req, HttpServletResponse resp,
                                    Map<String, String> valeurs, Map<String, String> erreurs)
            throws ServletException, IOException {
        req.setAttribute("valeurs", valeurs);
        req.setAttribute("erreurs", erreurs);
        req.setAttribute("roles", ROLES_PERSONNEL);
        render(req, resp, VUE_FORMULAIRE);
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

    /** Mot de passe tel que saisi (les espaces comptent) ; vide devient {@code null}. */
    private static String motDePasse(String brut) {
        return brut == null || brut.isEmpty() ? null : brut;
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
