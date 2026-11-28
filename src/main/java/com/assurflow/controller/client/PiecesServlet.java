package com.assurflow.controller.client;

import com.assurflow.controller.BaseServlet;
import com.assurflow.controller.UtilisateurSession;
import com.assurflow.service.RegleMetierException;
import com.assurflow.service.SinistreService;
import com.assurflow.util.Params;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.MultipartConfig;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.Part;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Dépôt de pièces justificatives sur un sinistre du client : POST {@code multipart/form-data}
 * avec un ou plusieurs {@code fichiers}. Le jeton CSRF et {@code sinistreId} passent dans l'URL
 * ({@code ?_csrf=…&sinistreId=…}, voir {@code CsrfFilter}) : quand un fichier dépasse les limites
 * de {@code @MultipartConfig}, Tomcat abandonne la lecture du corps entier et les champs du
 * formulaire sont perdus ; seuls les paramètres de l'URL restent lisibles, ce qui permet de
 * revenir sur la fiche du sinistre avec un message. Les règles sont dans {@link SinistreService}.
 *
 * <p>Le client est toujours celui de la session. Un fichier refusé n'empêche pas d'enregistrer
 * les autres ; les erreurs sont réunies dans un seul message.
 */
@WebServlet("/client/sinistres/pieces")
@MultipartConfig(maxFileSize = 5L * 1024 * 1024, maxRequestSize = 26L * 1024 * 1024)
public class PiecesServlet extends BaseServlet {

    private static final String CHAMP_FICHIERS = "fichiers";

    private final SinistreService sinistreService = new SinistreService();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        UtilisateurSession connecte = utilisateurCourant(req);
        Long clientId = connecte == null ? null : connecte.clientId();
        // lu dans l'URL (voir la Javadoc) ; parse aussi le corps multipart, sans lever d'exception
        Long sinistreId = Params.entier(req.getParameter("sinistreId"));
        if (clientId == null || sinistreId == null) {
            notFound(resp);
            return;
        }

        List<Part> fichiers;
        try {
            fichiers = req.getParts().stream()
                    .filter(p -> CHAMP_FICHIERS.equals(p.getName()) && p.getSubmittedFileName() != null
                            && !p.getSubmittedFileName().isBlank())
                    .toList();
        } catch (IllegalStateException e) {
            // taille d'un fichier ou de la requête au-delà des limites de @MultipartConfig
            flash(req, "danger", "Fichier trop gros : 5 Mo par fichier, 5 fichiers au maximum.");
            redirect(req, resp, "/client/sinistres/" + sinistreId);
            return;
        }
        if (fichiers.isEmpty()) {
            flash(req, "danger", "Choisissez au moins un fichier.");
            redirect(req, resp, "/client/sinistres/" + sinistreId);
            return;
        }

        int ajoutees = 0;
        List<String> erreurs = new ArrayList<>();
        for (Part fichier : fichiers) {
            try (InputStream contenu = fichier.getInputStream()) {
                sinistreService.ajouterPiece(clientId, sinistreId, fichier.getSubmittedFileName(),
                        fichier.getContentType(), fichier.getSize(), contenu);
                ajoutees++;
            } catch (RegleMetierException e) {
                erreurs.add(fichier.getSubmittedFileName() + " : " + e.getMessage());
            }
        }
        if (erreurs.isEmpty()) {
            flash(req, "success", ajoutees == 1 ? "Pièce ajoutée." : ajoutees + " pièces ajoutées.");
        } else {
            flash(req, "danger", String.join(" ", erreurs));
        }
        redirect(req, resp, "/client/sinistres/" + sinistreId);
    }
}
