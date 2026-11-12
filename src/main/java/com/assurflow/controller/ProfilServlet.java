package com.assurflow.controller;

import com.assurflow.model.Client;
import com.assurflow.model.Utilisateur;
import com.assurflow.service.CompteService;
import com.assurflow.service.RegleMetierException;
import com.assurflow.service.dto.ProfilDemande;
import com.assurflow.util.Params;
import com.assurflow.validation.ProfilValidator;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * « Mon profil » : un client consulte et modifie ses informations personnelles.
 * Son e-mail et son numéro client s'affichent mais ne se modifient pas.
 *
 * <p>Le client modifié est toujours celui de la session : aucun paramètre de la
 * requête ne désigne un autre client, ni ne peut changer l'e-mail.
 */
@WebServlet("/client/profil")
public class ProfilServlet extends BaseServlet {

    private static final String VUE = "client/profil";

    /** Champs du formulaire, réaffichés après une erreur. */
    private static final List<String> CHAMPS = List.of(
            "nom", "prenom", "telephone", "adresse", "codePostal", "ville", "dateNaissance");

    private final ProfilValidator validator = new ProfilValidator();
    private final CompteService compteService = new CompteService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        Optional<Client> client = clientDeLaSession(req);
        if (client.isEmpty()) {
            notFound(resp);
            return;
        }
        afficher(req, resp, client.get(), valeursDe(client.get()), new LinkedHashMap<>());
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        UtilisateurSession connecte = utilisateurCourant(req);
        if (connecte == null || connecte.clientId() == null) {
            notFound(resp);
            return;
        }

        ProfilDemande demande = new ProfilDemande(
                Params.texte(req.getParameter("nom")),
                Params.texte(req.getParameter("prenom")),
                Params.texte(req.getParameter("telephone")),
                Params.texte(req.getParameter("adresse")),
                Params.texte(req.getParameter("codePostal")),
                Params.texte(req.getParameter("ville")),
                Params.date(req.getParameter("dateNaissance")));

        Map<String, String> erreurs = validator.valider(demande);
        if (erreurs.isEmpty()) {
            try {
                Client modifie = compteService.modifierProfil(connecte.clientId(), demande);
                actualiserSession(req, connecte, modifie.getUtilisateur());
                flash(req, "success", "Vos informations ont été mises à jour.");
                redirect(req, resp, "/client/profil");
                return;
            } catch (RegleMetierException e) {
                notFound(resp);
                return;
            }
        }

        Optional<Client> client = compteService.profilDuClient(connecte.clientId());
        if (client.isEmpty()) {
            notFound(resp);
            return;
        }
        afficher(req, resp, client.get(), valeursSaisies(req), erreurs);
    }

    /** Client de l'utilisateur connecté ; l'identifiant vient de la session, jamais de la requête. */
    private Optional<Client> clientDeLaSession(HttpServletRequest req) {
        UtilisateurSession connecte = utilisateurCourant(req);
        if (connecte == null || connecte.clientId() == null) {
            return Optional.empty();
        }
        return compteService.profilDuClient(connecte.clientId());
    }

    /**
     * Remplace l'utilisateur de la session par une copie au nom et prénom à jour, pour que le
     * menu affiche le nouveau nom. {@code UtilisateurSession} est un record : on n'en modifie pas un.
     */
    private void actualiserSession(HttpServletRequest req, UtilisateurSession ancien, Utilisateur modifie) {
        req.getSession().setAttribute(UTILISATEUR, new UtilisateurSession(
                ancien.id(), modifie.getPrenom(), modifie.getNom(), ancien.role(), ancien.clientId()));
    }

    private void afficher(HttpServletRequest req, HttpServletResponse resp, Client client,
                          Map<String, String> valeurs, Map<String, String> erreurs)
            throws ServletException, IOException {
        req.setAttribute("client", client);
        req.setAttribute("valeurs", valeurs);
        req.setAttribute("erreurs", erreurs);
        render(req, resp, VUE);
    }

    /** Valeurs enregistrées, pour pré-remplir le formulaire. */
    private static Map<String, String> valeursDe(Client client) {
        Utilisateur utilisateur = client.getUtilisateur();
        Map<String, String> valeurs = new LinkedHashMap<>();
        valeurs.put("nom", utilisateur.getNom());
        valeurs.put("prenom", utilisateur.getPrenom());
        valeurs.put("telephone", utilisateur.getTelephone() == null ? "" : utilisateur.getTelephone());
        valeurs.put("adresse", client.getAdresse());
        valeurs.put("codePostal", client.getCodePostal());
        valeurs.put("ville", client.getVille());
        valeurs.put("dateNaissance", client.getDateNaissance().toString());
        return valeurs;
    }

    /** Valeurs saisies, pour réafficher le formulaire après une erreur. */
    private static Map<String, String> valeursSaisies(HttpServletRequest req) {
        Map<String, String> valeurs = new LinkedHashMap<>();
        for (String champ : CHAMPS) {
            String brut = req.getParameter(champ);
            valeurs.put(champ, brut == null ? "" : brut.trim());
        }
        return valeurs;
    }
}
