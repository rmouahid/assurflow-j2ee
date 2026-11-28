package com.assurflow.controller.agent;

import com.assurflow.controller.BaseServlet;
import com.assurflow.dao.PaiementDao;
import com.assurflow.model.ModePaiement;
import com.assurflow.model.Paiement;
import com.assurflow.model.StatutPaiement;
import com.assurflow.service.PaiementService;
import com.assurflow.service.RegleMetierException;
import com.assurflow.util.Page;
import com.assurflow.util.Params;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Liste des échéances et enregistrement des règlements dans l'espace agent. */
@WebServlet("/agent/paiements/*")
public class PaiementsServlet extends BaseServlet {

    private static final String LISTE = "/agent/paiements";

    private final PaiementDao paiementDao;
    private final PaiementService paiementService;

    public PaiementsServlet() {
        this(new PaiementDao(), new PaiementService());
    }

    PaiementsServlet(PaiementDao paiementDao, PaiementService paiementService) {
        this.paiementDao = paiementDao;
        this.paiementService = paiementService;
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        if (!segments(req).isEmpty()) {
            notFound(resp);
            return;
        }
        String texte = Params.texte(req.getParameter("q"));
        StatutPaiement statut = lireEnum(StatutPaiement.class, req.getParameter("statut"));
        boolean enRetard = "1".equals(req.getParameter("enRetard"));
        int numero = Params.page(req.getParameter("page"));

        long total = paiementDao.compter(texte, statut, enRetard);
        List<Paiement> elements = paiementDao.rechercher(texte, statut, enRetard, numero, Page.TAILLE);
        Map<String, String> filtres = new LinkedHashMap<>();
        filtres.put("q", texte);
        filtres.put("statut", statut == null ? null : statut.name());
        filtres.put("enRetard", enRetard ? "1" : null);

        req.setAttribute("page", new Page<>(elements, numero, Page.TAILLE, total));
        req.setAttribute("q", texte);
        req.setAttribute("statut", statut);
        req.setAttribute("enRetard", enRetard);
        req.setAttribute("filtresUrl", ContratsServlet.parametresUrl(filtres));
        req.setAttribute("formatDate", ContratsServlet.FORMAT_DATE);
        req.setAttribute("modesPaiement", ModePaiement.values());
        req.setAttribute("aujourdhui", LocalDate.now());
        render(req, resp, "agent/paiements");
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        List<String> chemin = segments(req);
        Long id = chemin.size() == 2 && "enregistrer".equals(chemin.get(1)) ? Params.entier(chemin.get(0)) : null;
        if (id == null || id <= 0) {
            notFound(resp);
            return;
        }

        LocalDate date = Params.date(req.getParameter("datePaiement"));
        ModePaiement mode = lireEnum(ModePaiement.class, req.getParameter("modePaiement"));
        try {
            paiementService.enregistrer(id, date, mode);
            flash(req, "success", "Paiement enregistré.");
        } catch (RegleMetierException e) {
            flash(req, "danger", e.getMessage());
        }
        Long contratRetour = Params.entier(req.getParameter("contratRetour"));
        String retour = contratRetour != null && contratRetour > 0 ? "/agent/contrats/" + contratRetour : LISTE;
        redirect(req, resp, retour);
    }

    private static <E extends Enum<E>> E lireEnum(Class<E> type, String brut) {
        String valeur = Params.texte(brut);
        if (valeur == null) {
            return null;
        }
        try {
            return Enum.valueOf(type, valeur);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
