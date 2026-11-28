package com.assurflow.controller.admin;

import com.assurflow.controller.BaseServlet;
import com.assurflow.model.Garantie;
import com.assurflow.model.TypeAssurance;
import com.assurflow.service.RegleMetierException;
import com.assurflow.service.TypeAssuranceService;
import com.assurflow.service.dto.TypeAssuranceDemande;
import com.assurflow.util.Params;
import com.assurflow.validation.TypeAssuranceValidator;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Types d'assurance côté administrateur :
 * <ul>
 *     <li>{@code /admin/types-assurance} : la liste ;</li>
 *     <li>{@code /admin/types-assurance/nouveau} : le formulaire de création ;</li>
 *     <li>{@code /admin/types-assurance/{id}/modifier} : le formulaire de modification (le code reste fixe) ;</li>
 *     <li>{@code POST /admin/types-assurance/{id}/desactiver} : retire le type de la souscription ;</li>
 *     <li>{@code POST /admin/types-assurance/{id}/reactiver} : le propose de nouveau.</li>
 * </ul>
 */
@WebServlet("/admin/types-assurance/*")
public class TypesAssuranceServlet extends BaseServlet {

    private static final String VUE_LISTE = "admin/types-assurance";
    private static final String VUE_FORMULAIRE = "admin/type-assurance-form";
    private static final String NOUVEAU = "nouveau";
    private static final String MODIFIER = "modifier";
    private static final String LISTE = "/admin/types-assurance";

    /** Clé de l'erreur qui concerne le formulaire entier et non un champ. */
    static final String ERREUR_FORMULAIRE = "formulaire";

    private final TypeAssuranceService typeService = new TypeAssuranceService();
    private final TypeAssuranceValidator validator = new TypeAssuranceValidator();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        List<String> segments = segments(req);
        if (segments.isEmpty()) {
            req.setAttribute("types", typeService.lister());
            render(req, resp, VUE_LISTE);
        } else if (segments.equals(List.of(NOUVEAU))) {
            afficherFormulaire(req, resp, null, new LinkedHashMap<>(), Set.of(), new LinkedHashMap<>());
        } else if (segments.size() == 2 && segments.get(1).equals(MODIFIER)) {
            Optional<TypeAssurance> type = trouver(segments.get(0));
            if (type.isEmpty()) {
                notFound(resp);
                return;
            }
            Set<Long> cochees = new LinkedHashSet<>();
            for (Garantie g : type.get().getGarantiesDisponibles()) {
                cochees.add(g.getId());
            }
            afficherFormulaire(req, resp, type.get(), valeurs(type.get()), cochees, new LinkedHashMap<>());
        } else {
            notFound(resp);
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        List<String> segments = segments(req);
        if (segments.equals(List.of(NOUVEAU))) {
            enregistrer(req, resp, null);
        } else if (segments.size() == 2) {
            Optional<TypeAssurance> type = trouver(segments.get(0));
            if (type.isEmpty()) {
                notFound(resp);
                return;
            }
            switch (segments.get(1)) {
                case MODIFIER -> enregistrer(req, resp, type.get());
                case "desactiver" -> changerEtat(req, resp, type.get(), false);
                case "reactiver" -> changerEtat(req, resp, type.get(), true);
                default -> notFound(resp);
            }
        } else {
            notFound(resp);
        }
    }

    /** Création ({@code existant == null}) ou modification ; en cas d'erreur, réaffiche le formulaire. */
    private void enregistrer(HttpServletRequest req, HttpServletResponse resp, TypeAssurance existant)
            throws ServletException, IOException {
        // Le code d'un type existant n'est jamais lu de la requête.
        String code = existant != null ? existant.getCode() : Params.texte(req.getParameter("code"));
        Set<Long> garantieIds = new LinkedHashSet<>();
        String[] bruts = req.getParameterValues("garantieIds");
        if (bruts != null) {
            for (String brut : bruts) {
                Long id = Params.entier(brut);
                if (id != null) {
                    garantieIds.add(id);
                }
            }
        }
        TypeAssuranceDemande demande = new TypeAssuranceDemande(
                code,
                Params.texte(req.getParameter("nom")),
                Params.texte(req.getParameter("description")),
                Params.montant(req.getParameter("prixBase")),
                garantieIds);

        Map<String, String> erreurs = validator.valider(demande);
        if (erreurs.isEmpty()) {
            try {
                if (existant == null) {
                    TypeAssurance cree = typeService.creer(demande);
                    flash(req, "success", "Le type « " + cree.getNom() + " » a été créé.");
                } else {
                    typeService.modifier(existant.getId(), demande);
                    flash(req, "success", "Le type « " + demande.nom() + " » a été modifié.");
                }
                redirect(req, resp, LISTE);
                return;
            } catch (RegleMetierException e) {
                erreurs.put(TypeAssuranceService.CODE_EXISTANT.equals(e.getMessage()) ? "code" : ERREUR_FORMULAIRE,
                        e.getMessage());
            }
        }
        Map<String, String> valeurs = new LinkedHashMap<>();
        for (String champ : List.of("code", "nom", "description", "prixBase")) {
            String brut = req.getParameter(champ);
            valeurs.put(champ, brut == null ? "" : brut.trim());
        }
        if (existant != null) {
            valeurs.put("code", existant.getCode());
        }
        afficherFormulaire(req, resp, existant, valeurs, garantieIds, erreurs);
    }

    private void changerEtat(HttpServletRequest req, HttpServletResponse resp, TypeAssurance type, boolean actif)
            throws IOException {
        try {
            if (actif) {
                typeService.reactiver(type.getId());
                flash(req, "success", "Le type « " + type.getNom() + " » est de nouveau proposé.");
            } else {
                typeService.desactiver(type.getId());
                flash(req, "success", "Le type « " + type.getNom() + " » n'est plus proposé à la souscription.");
            }
        } catch (RegleMetierException e) {
            flash(req, "danger", e.getMessage());
        }
        redirect(req, resp, LISTE);
    }

    /** Type de l'identifiant du segment d'URL ; vide si illisible ou inconnu. */
    private Optional<TypeAssurance> trouver(String segment) {
        return typeService.trouver(Params.entier(segment));
    }

    private static Map<String, String> valeurs(TypeAssurance t) {
        Map<String, String> valeurs = new LinkedHashMap<>();
        valeurs.put("code", t.getCode());
        valeurs.put("nom", t.getNom());
        valeurs.put("description", t.getDescription());
        valeurs.put("prixBase", t.getPrixBase().toPlainString());
        return valeurs;
    }

    /**
     * @param type    type modifié, ou {@code null} en création
     * @param cochees identifiants des garanties à cocher
     */
    private void afficherFormulaire(HttpServletRequest req, HttpServletResponse resp, TypeAssurance type,
                                    Map<String, String> valeurs, Set<Long> cochees, Map<String, String> erreurs)
            throws ServletException, IOException {
        req.setAttribute("type", type);
        req.setAttribute("valeurs", valeurs);
        req.setAttribute("erreurs", erreurs);
        req.setAttribute("garanties", typeService.garantiesProposees());
        req.setAttribute("cochees", cochees);
        render(req, resp, VUE_FORMULAIRE);
    }
}
