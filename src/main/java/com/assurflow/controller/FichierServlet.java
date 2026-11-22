package com.assurflow.controller;

import com.assurflow.model.PieceJustificative;
import com.assurflow.service.SinistreService;
import com.assurflow.util.Params;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * Sert une pièce justificative : {@code /fichiers/{pieceId}}. Un client n'accède qu'aux pièces
 * de ses sinistres, un agent ou un administrateur à toutes ; tout autre cas répond 404, sans
 * distinguer une pièce inexistante d'une pièce d'autrui. Le chemin de stockage n'est jamais
 * exposé : le fichier est lu côté serveur.
 */
@WebServlet("/fichiers/*")
public class FichierServlet extends BaseServlet {

    private final SinistreService sinistreService = new SinistreService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        UtilisateurSession connecte = utilisateurCourant(req);
        if (connecte == null) {
            redirect(req, resp, "/connexion");
            return;
        }
        List<String> segments = segments(req);
        Long pieceId = segments.size() == 1 ? Params.entier(segments.get(0)) : null;
        Optional<PieceJustificative> piece =
                sinistreService.pieceAccessible(pieceId, connecte.role(), connecte.clientId());
        if (piece.isEmpty()) {
            notFound(resp);
            return;
        }
        Path fichier = sinistreService.fichierDe(piece.get());
        if (!Files.isRegularFile(fichier)) {
            notFound(resp);
            return;
        }
        resp.setContentType(piece.get().getTypeMime());
        resp.setContentLengthLong(Files.size(fichier));
        resp.setHeader("X-Content-Type-Options", "nosniff");
        resp.setHeader("Cache-Control", "private, no-store");
        resp.setHeader("Content-Disposition", dispositionInline(piece.get().getNomOriginal()));
        Files.copy(fichier, resp.getOutputStream());
    }

    /**
     * {@code Content-Disposition: inline} avec le nom d'origine : version ASCII entre guillemets
     * (guillemets, barres obliques inverses et caractères non ASCII neutralisés) et version
     * {@code filename*} encodée en UTF-8.
     */
    static String dispositionInline(String nom) {
        StringBuilder ascii = new StringBuilder();
        for (char c : nom.toCharArray()) {
            ascii.append(c < 0x20 || c > 0x7E || c == '"' || c == '\\' ? '_' : c);
        }
        String encode = URLEncoder.encode(nom, StandardCharsets.UTF_8).replace("+", "%20");
        return "inline; filename=\"" + ascii + "\"; filename*=UTF-8''" + encode;
    }
}
