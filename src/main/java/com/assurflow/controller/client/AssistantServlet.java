package com.assurflow.controller.client;

import com.assurflow.ai.AssistantService;
import com.assurflow.ai.LlmIndisponibleException;
import com.assurflow.controller.BaseServlet;
import com.assurflow.controller.UtilisateurSession;
import com.assurflow.service.RegleMetierException;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Page de discussion avec l'assistant : GET affiche l'historique, POST envoie la question puis
 * redirige vers la page (PRG). Le client est toujours celui de la session.
 *
 * <p>Une question refusée (limite horaire, longueur) ou un assistant indisponible donne un
 * message flash ; la question saisie est gardée en session pour être réaffichée dans la zone
 * de saisie.
 */
@WebServlet("/client/assistant")
public class AssistantServlet extends BaseServlet {

    static final String VUE = "client/assistant";
    static final String CHEMIN = "/client/assistant";
    /** Attribut de session : question non envoyée, à réafficher après la redirection. */
    static final String QUESTION_EN_ATTENTE = "assistantQuestion";
    static final List<String> SUGGESTIONS = List.of(
            "Quels sont mes contrats actifs ?",
            "Quelles garanties propose l'assurance auto ?",
            "Comment déclarer un sinistre ?",
            "Quels documents fournir pour un vol ?",
            "Quelle différence entre la garantie vol et la garantie incendie ?",
            "Où en est mon dernier sinistre ?");
    private static final DateTimeFormatter FORMAT_HORODATAGE = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final AssistantService assistantService;

    public AssistantServlet() {
        this(new AssistantService());
    }

    AssistantServlet(AssistantService assistantService) {
        this.assistantService = assistantService;
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        Long clientId = clientId(req);
        if (clientId == null) {
            notFound(resp);
            return;
        }
        HttpSession session = req.getSession(false);
        if (session != null && session.getAttribute(QUESTION_EN_ATTENTE) != null) {
            req.setAttribute("question", session.getAttribute(QUESTION_EN_ATTENTE));
            session.removeAttribute(QUESTION_EN_ATTENTE);
        }
        req.setAttribute("messages", assistantService.historique(clientId));
        req.setAttribute("configure", assistantService.estConfigure());
        req.setAttribute("suggestions", SUGGESTIONS);
        req.setAttribute("questionMax", AssistantService.QUESTION_MAX);
        req.setAttribute("formatHorodatage", FORMAT_HORODATAGE);
        render(req, resp, VUE);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Long clientId = clientId(req);
        if (clientId == null) {
            notFound(resp);
            return;
        }
        String question = req.getParameter("question");
        try {
            assistantService.repondre(clientId, question);
        } catch (RegleMetierException | LlmIndisponibleException e) {
            flash(req, "danger", e.getMessage());
            if (question != null && !question.isBlank()) {
                req.getSession().setAttribute(QUESTION_EN_ATTENTE, question);
            }
        }
        redirect(req, resp, CHEMIN);
    }

    private Long clientId(HttpServletRequest req) {
        UtilisateurSession utilisateur = utilisateurCourant(req);
        return utilisateur == null ? null : utilisateur.clientId();
    }
}
