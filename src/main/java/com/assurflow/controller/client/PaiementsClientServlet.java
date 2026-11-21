package com.assurflow.controller.client;

import com.assurflow.controller.BaseServlet;
import com.assurflow.controller.UtilisateurSession;
import com.assurflow.model.Contrat;
import com.assurflow.service.ContratService;
import com.assurflow.service.PaiementService;
import com.assurflow.util.Params;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.format.DateTimeFormatter;

/** Échéances et historique du client connecté, éventuellement filtrés par contrat. */
@WebServlet("/client/paiements")
public class PaiementsClientServlet extends BaseServlet {

    private static final DateTimeFormatter FORMAT_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final ContratService contratService;
    private final PaiementService paiementService;

    public PaiementsClientServlet() {
        this(new ContratService(), new PaiementService());
    }

    PaiementsClientServlet(ContratService contratService, PaiementService paiementService) {
        this.contratService = contratService;
        this.paiementService = paiementService;
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        UtilisateurSession utilisateur = utilisateurCourant(req);
        if (utilisateur == null || utilisateur.clientId() == null) {
            notFound(resp);
            return;
        }

        Long clientId = utilisateur.clientId();
        String filtre = req.getParameter("contrat");
        PaiementService.ResumeClient resume;
        if (filtre == null) {
            resume = paiementService.resumeClient(clientId);
        } else {
            Long contratId = Params.entier(filtre);
            if (contratId == null || contratId <= 0) {
                notFound(resp);
                return;
            }
            Contrat contrat = contratService.contratDuClient(contratId, clientId).orElse(null);
            if (contrat == null) {
                notFound(resp);
                return;
            }
            req.setAttribute("contrat", contrat);
            resume = paiementService.resumeClient(clientId, contratId);
        }

        req.setAttribute("resume", resume);
        req.setAttribute("formatDate", FORMAT_DATE);
        render(req, resp, "client/paiements");
    }
}
