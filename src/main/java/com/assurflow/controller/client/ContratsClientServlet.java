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
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Contrats du client. Pour l'instant : la demande de souscription en deux étapes,
 * {@code /client/contrats/nouveau}.
 * <ol>
 *     <li>GET sans paramètre : choix du type d'assurance ;</li>
 *     <li>GET {@code ?type={id}} : choix des garanties, de la date de début et de la
 *         fréquence ; un premier POST affiche la prime estimée, un second
 *         ({@code action=confirmer}) envoie la demande.</li>
 * </ol>
 *
 * <p>Le client du contrat est toujours celui de la session : aucun paramètre de la
 * requête ne le désigne.
 */
@WebServlet("/client/contrats/*")
public class ContratsClientServlet extends BaseServlet {

    private static final String VUE_TYPE = "client/contrat-type";
    private static final String VUE_FORMULAIRE = "client/contrat-form";
    private static final String NOUVEAU = "nouveau";

    /** Clé de l'erreur qui concerne le formulaire entier et non un champ. */
    static final String ERREUR_FORMULAIRE = "formulaire";

    private final ContratValidator validator = new ContratValidator();
    private final ContratService contratService = new ContratService();
    private final TypeAssuranceDao typeAssuranceDao = new TypeAssuranceDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        if (!estNouveau(req) || clientId(req) == null) {
            notFound(resp);
            return;
        }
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

    /** Seule l'adresse {@code /client/contrats/nouveau} est servie pour l'instant. */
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
