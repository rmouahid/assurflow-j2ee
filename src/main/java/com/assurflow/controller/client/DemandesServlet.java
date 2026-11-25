package com.assurflow.controller.client;

import com.assurflow.controller.BaseServlet;
import com.assurflow.controller.UtilisateurSession;
import com.assurflow.service.HistoriqueService;
import com.assurflow.service.dto.DemandeLigne;
import com.assurflow.util.Params;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;

/** Affiche l'historique des demandes du client connecté. */
@WebServlet("/client/demandes")
public class DemandesServlet extends BaseServlet {

    private final HistoriqueService historiqueService = new HistoriqueService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        UtilisateurSession utilisateur = utilisateurCourant(req);
        if (utilisateur == null || utilisateur.clientId() == null) {
            notFound(resp);
            return;
        }

        List<DemandeLigne> demandes = historiqueService.demandesDuClient(utilisateur.clientId());
        String type = Params.texte(req.getParameter("type"));
        if (DemandeLigne.SOUSCRIPTION.equals(type) || DemandeLigne.SINISTRE.equals(type)) {
            demandes = demandes.stream().filter(demande -> type.equals(demande.type())).toList();
            req.setAttribute("typeSelectionne", type);
        }

        req.setAttribute("demandes", demandes);
        req.setAttribute("formatDate", ContratsClientServlet.FORMAT_DATE);
        render(req, resp, "client/demandes");
    }
}
