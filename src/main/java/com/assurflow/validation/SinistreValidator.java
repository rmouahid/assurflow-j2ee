package com.assurflow.validation;

import com.assurflow.service.dto.SinistreDemande;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Règles de saisie de la déclaration d'un sinistre (issue « déclaration d'un sinistre »).
 * Ce qui dépend du contrat (contrat du client, actif, garantie, période) est vérifié par
 * {@code SinistreService}, qui a besoin de la base.
 */
public class SinistreValidator {

    static final String TYPE = "Choisissez un type de sinistre.";
    static final String DATE = "La date doit être comprise dans la période du contrat et ne pas être future.";
    static final String MONTANT = "Le montant estimé doit être positif.";
    static final String DESCRIPTION = "Décrivez le sinistre en 20 caractères au moins.";

    /** Erreurs par nom de champ, dans l'ordre du formulaire ; vide si tout est bon. */
    public Map<String, String> valider(SinistreDemande d) {
        return valider(d, LocalDate.now());
    }

    Map<String, String> valider(SinistreDemande d, LocalDate aujourdhui) {
        Map<String, String> erreurs = new LinkedHashMap<>();

        if (d.typeSinistre() == null) {
            erreurs.put("typeSinistre", TYPE);
        }
        // la période du contrat est vérifiée par le service, ici seulement « pas dans le futur »
        if (d.dateSurvenance() == null || d.dateSurvenance().isAfter(aujourdhui)) {
            erreurs.put("dateSurvenance", DATE);
        }
        if (d.montantEstime() == null || d.montantEstime().compareTo(BigDecimal.ZERO) <= 0) {
            erreurs.put("montantEstime", MONTANT);
        }
        String description = d.description() == null ? "" : d.description().trim();
        if (description.length() < 20 || description.length() > 2000) {
            erreurs.put("description", DESCRIPTION);
        }
        return erreurs;
    }
}
