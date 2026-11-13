package com.assurflow.controller.client;

import com.assurflow.controller.BaseServlet;
import com.assurflow.controller.UtilisateurSession;
import com.assurflow.dao.TypeAssuranceDao;
import com.assurflow.model.Contrat;
import com.assurflow.model.FrequencePaiement;
import com.assurflow.model.Garantie;
import com.assurflow.model.TypeAssurance;
import com.assurflow.service.ContratService;
import com.assurflow.service.RegleMetierException;
import com.assurflow.service.dto.ContratDemande;
import com.assurflow.util.Params;
import com.assurflow.validation.ContratValidator;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Contrats du client :
 * <ul>
 *     <li>{@code /client/contrats} : ses contrats ;</li>
 *     <li>{@code /client/contrats/{id}} : la fiche d'un de ses contrats et ses garanties ;</li>
 *     <li>{@code /client/contrats/nouveau} : la demande de souscription en deux étapes.
 *         GET sans paramètre : choix du type d'assurance ; GET {@code ?type={id}} :
 *         choix des garanties, de la date de début et de la fréquence ; un premier
 *         POST affiche la prime estimée, un second ({@code action=confirmer}) envoie la demande.</li>
 * </ul>
 *
 * <p>Le client est toujours celui de la session : aucun paramètre de la requête ne
 * le désigne, et le contrat d'un autre client donne 404.
 */
@WebServlet("/client/contrats/*")
public class ContratsClientServlet extends BaseServlet {

    private static final String VUE_LISTE = "client/contrats";
    private static final String VUE_DETAIL = "client/contrat";
    private static final String VUE_TYPE = "client/contrat-type";
    private static final String VUE_FORMULAIRE = "client/contrat-form";
    private static final String NOUVEAU = "nouveau";

    /** Format des dates affichées ; les JSP l'utilisent par {@code ${date.format(formatDate)}}. */
    static final DateTimeFormatter FORMAT_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** Clé de l'erreur qui concerne le formulaire entier et non un champ. */
    static final String ERREUR_FORMULAIRE = "formulaire";

    private final ContratValidator validator = new ContratValidator();
    private final ContratService contratService = new ContratService();
    private final TypeAssuranceDao typeAssuranceDao = new TypeAssuranceDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        Long clientId = clientId(req);
        List<String> segments = segments(req);
        if (clientId == null || segments.size() > 1) {
            notFound(resp);
        } else if (segments.isEmpty()) {
            afficherListe(req, resp, clientId);
        } else if (segments.get(0).equals(NOUVEAU)) {
            afficherNouveau(req, resp);
        } else {
            afficherDetail(req, resp, clientId, Params.entier(segments.get(0)));
        }
    }

    /** {@code /client/contrats} : cartes des contrats du client. */
    private void afficherListe(HttpServletRequest req, HttpServletResponse resp, Long clientId)
            throws ServletException, IOException {
        List<Contrat> contrats = contratService.contratsDuClient(clientId);
        LocalDate aujourdhui = LocalDate.now();
        Set<Long> renouvelables = new HashSet<>();
        for (Contrat contrat : contrats) {
            if (contratService.estRenouvelable(contrat, aujourdhui)) {
                renouvelables.add(contrat.getId());
            }
        }
        req.setAttribute("contrats", contrats);
        req.setAttribute("renouvelables", renouvelables);
        req.setAttribute("formatDate", FORMAT_DATE);
        render(req, resp, VUE_LISTE);
    }

    /**
     * {@code /client/contrats/{id}} : fiche d'un contrat du client. Le contrat d'un
     * autre client, ou un identifiant illisible, donne 404.
     */
    private void afficherDetail(HttpServletRequest req, HttpServletResponse resp, Long clientId, Long contratId)
            throws ServletException, IOException {
        Optional<Contrat> contrat = contratService.contratDuClient(contratId, clientId);
        if (contrat.isEmpty()) {
            notFound(resp);
            return;
        }
        List<Garantie> garanties = contrat.get().getGaranties().stream()
                .sorted(Comparator.comparing(Garantie::getNom))
                .toList();
        req.setAttribute("contrat", contrat.get());
        req.setAttribute("garanties", garanties);
        req.setAttribute("renouvelable", contratService.estRenouvelable(contrat.get(), LocalDate.now()));
        req.setAttribute("formatDate", FORMAT_DATE);
        render(req, resp, VUE_DETAIL);
    }

    /** {@code /client/contrats/nouveau} : étape 1 (choix du type) ou 2 ({@code ?type={id}}). */
    private void afficherNouveau(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        String typeParam = req.getParameter("type");
        if (typeParam == null) {
            req.setAttribute("types", typeAssuranceDao.findActifs());
            render(req, resp, VUE_TYPE);
            return;
        }
        Optional<TypeAssurance> type = typeActif(Params.entier(typeParam));
        if (type.isEmpty()) {
            notFound(resp);
            return;
        }
        Map<String, String> valeurs = new LinkedHashMap<>();
        valeurs.put("dateDebut", LocalDate.now().toString());
        valeurs.put("frequencePaiement", "");
        afficherFormulaire(req, resp, type.get(), Set.of(), valeurs, new LinkedHashMap<>(), null);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        Long clientId = clientId(req);
        if (!estNouveau(req) || clientId == null) {
            notFound(resp);
            return;
        }
        Long typeId = Params.entier(req.getParameter("type"));
        Optional<TypeAssurance> type = typeActif(typeId);
        if (type.isEmpty()) {
            flash(req, "warning", "Ce type d'assurance n'est pas disponible. Choisissez-en un autre.");
            redirect(req, resp, "/client/contrats/nouveau");
            return;
        }

        Set<Long> garantieIds = garantiesCochees(req);
        LocalDate dateDebut = Params.date(req.getParameter("dateDebut"));
        FrequencePaiement frequence = frequence(req.getParameter("frequencePaiement"));

        Map<String, String> erreurs = validator.valider(garantieIds, dateDebut, frequence);
        BigDecimal primeEstimee = null;
        if (erreurs.isEmpty()) {
            try {
                if ("confirmer".equals(req.getParameter("action"))) {
                    Contrat contrat = contratService.creer(new ContratDemande(
                            clientId, typeId, garantieIds, dateDebut, null, frequence), null);
                    flash(req, "success", "Votre demande " + contrat.getNumero()
                            + " a été envoyée. Un agent va l'étudier.");
                    redirect(req, resp, "/client/contrats/" + contrat.getId());
                    return;
                }
                primeEstimee = contratService.estimerPrime(typeId, garantieIds);
            } catch (RegleMetierException e) {
                erreurs.put(ERREUR_FORMULAIRE, e.getMessage());
            }
        }

        Map<String, String> valeurs = new LinkedHashMap<>();
        valeurs.put("dateDebut", saisi(req, "dateDebut"));
        valeurs.put("frequencePaiement", saisi(req, "frequencePaiement"));
        afficherFormulaire(req, resp, type.get(), garantieIds, valeurs, erreurs, primeEstimee);
    }

    /** Les POST ne sont acceptés que sur {@code /client/contrats/nouveau}. */
    private boolean estNouveau(HttpServletRequest req) {
        return segments(req).equals(List.of(NOUVEAU));
    }

    /** Client de la session ; {@code null} si l'utilisateur n'a pas de profil client. */
    private Long clientId(HttpServletRequest req) {
        UtilisateurSession connecte = utilisateurCourant(req);
        return connecte == null ? null : connecte.clientId();
    }

    private Optional<TypeAssurance> typeActif(Long id) {
        return typeAssuranceDao.findAvecGaranties(id).filter(TypeAssurance::isActif);
    }

    /**
     * @param selection    garanties cochées
     * @param primeEstimee prime à afficher avant confirmation, ou {@code null}
     */
    private void afficherFormulaire(HttpServletRequest req, HttpServletResponse resp, TypeAssurance type,
                                    Set<Long> selection, Map<String, String> valeurs,
                                    Map<String, String> erreurs, BigDecimal primeEstimee)
            throws ServletException, IOException {
        List<Garantie> garanties = type.getGarantiesDisponibles().stream()
                .filter(Garantie::isActif)
                .sorted(Comparator.comparing(Garantie::getNom))
                .toList();
        req.setAttribute("type", type);
        req.setAttribute("garanties", garanties);
        req.setAttribute("selection", selection);
        req.setAttribute("valeurs", valeurs);
        req.setAttribute("erreurs", erreurs);
        req.setAttribute("primeEstimee", primeEstimee);
        req.setAttribute("aujourdhui", LocalDate.now().toString());
        render(req, resp, VUE_FORMULAIRE);
    }

    /** Identifiants des cases {@code garanties} cochées ; les valeurs illisibles sont ignorées. */
    private static Set<Long> garantiesCochees(HttpServletRequest req) {
        Set<Long> ids = new LinkedHashSet<>();
        String[] valeurs = req.getParameterValues("garanties");
        if (valeurs != null) {
            for (String valeur : valeurs) {
                Long id = Params.entier(valeur);
                if (id != null) {
                    ids.add(id);
                }
            }
        }
        return ids;
    }

    /** Fréquence saisie ({@code MENSUELLE}…), ou {@code null} si absente ou inconnue. */
    static FrequencePaiement frequence(String brut) {
        String texte = Params.texte(brut);
        if (texte == null) {
            return null;
        }
        try {
            return FrequencePaiement.valueOf(texte);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static String saisi(HttpServletRequest req, String champ) {
        String brut = req.getParameter(champ);
        return brut == null ? "" : brut.trim();
    }
}
