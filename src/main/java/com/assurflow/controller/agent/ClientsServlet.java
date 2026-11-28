package com.assurflow.controller.agent;

import com.assurflow.controller.BaseServlet;
import com.assurflow.dao.ClientDao;
import com.assurflow.dao.ContratDao;
import com.assurflow.dao.SinistreDao;
import com.assurflow.model.Client;
import com.assurflow.util.Page;
import com.assurflow.util.Params;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

/**
 * Clients côté agent (et admin, qui a accès à {@code /agent/*}) :
 * {@code /agent/clients}, la recherche paginée, et {@code /agent/clients/{id}}, la fiche.
 *
 * <p>Paramètres de la liste, facultatifs : {@code q} (numéro client, nom, prénom, e-mail
 * ou ville) et {@code page} (à partir de 0).
 */
@WebServlet("/agent/clients/*")
public class ClientsServlet extends BaseServlet {

    private static final String VUE_LISTE = "agent/clients";
    private static final String VUE_FICHE = "agent/client";

    private final ClientDao clientDao = new ClientDao();
    private final ContratDao contratDao = new ContratDao();
    private final SinistreDao sinistreDao = new SinistreDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        List<String> segments = segments(req);
        if (segments.isEmpty()) {
            afficherListe(req, resp);
        } else if (segments.size() == 1) {
            afficherFiche(req, resp, Params.entier(segments.get(0)));
        } else {
            notFound(resp);
        }
    }

    /** {@code /agent/clients} : recherche, tableau des clients et pagination. */
    private void afficherListe(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        String texte = Params.texte(req.getParameter("q"));
        int numero = Params.page(req.getParameter("page"));

        List<Client> clients = clientDao.rechercher(texte, numero, Page.TAILLE);
        Page<Client> page = new Page<>(clients, numero, Page.TAILLE, clientDao.compter(texte));

        req.setAttribute("page", page);
        req.setAttribute("q", texte == null ? "" : texte);
        req.setAttribute("filtresUrl",
                texte == null ? "" : "?q=" + URLEncoder.encode(texte, StandardCharsets.UTF_8));
        req.setAttribute("formatDate", ContratsServlet.FORMAT_DATE);
        render(req, resp, VUE_LISTE);
    }

    /**
     * {@code /agent/clients/{id}} : coordonnées, contrats et sinistres du client. Tout est
     * chargé ici, la JSP ne fait aucune requête. Un identifiant inexistant ou illisible
     * donne 404.
     */
    private void afficherFiche(HttpServletRequest req, HttpServletResponse resp, Long id)
            throws ServletException, IOException {
        Optional<Client> client = clientDao.findFiche(id);
        if (client.isEmpty()) {
            notFound(resp);
            return;
        }
        req.setAttribute("client", client.get());
        req.setAttribute("contrats", contratDao.findByClientAvecType(id));
        req.setAttribute("sinistres", sinistreDao.findByClientAvecContrat(id));
        req.setAttribute("formatDate", ContratsServlet.FORMAT_DATE);
        render(req, resp, VUE_FICHE);
    }
}
