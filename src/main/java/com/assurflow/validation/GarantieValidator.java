package com.assurflow.validation;

import com.assurflow.service.dto.GarantieDemande;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Règles de saisie du formulaire d'une garantie. L'unicité du code est vérifiée
 * ensuite par {@code GarantieService}, qui seul peut interroger la base.
 */
public class GarantieValidator {

    static final String CODE = "Le code doit contenir de 2 à 30 lettres majuscules ou « _ ».";
    static final String NOM = "Le nom est obligatoire.";
    static final String PLAFOND = "Le plafond doit être positif.";
    static final String FRANCHISE = "La franchise doit être positive et inférieure au plafond.";
    static final String TARIF = "Le tarif annuel doit être positif.";

    private static final Pattern FORMAT_CODE = Pattern.compile("^[A-Z_]{2,30}$");
    private static final int NOM_MAX = 100;

    /**
     * Valide la demande ; renvoie les erreurs par nom de champ ({@code code}, {@code nom},
     * {@code plafond}, {@code franchise}, {@code tarifAnnuel}), dans l'ordre du formulaire.
     * Vide si tout est valide.
     */
    public Map<String, String> valider(GarantieDemande d) {
        Map<String, String> erreurs = new LinkedHashMap<>();
        if (d.code() == null || !FORMAT_CODE.matcher(d.code()).matches()) {
            erreurs.put("code", CODE);
        }
        if (d.nom() == null || d.nom().isBlank() || d.nom().length() > NOM_MAX) {
            erreurs.put("nom", NOM);
        }
        if (!positif(d.plafond())) {
            erreurs.put("plafond", PLAFOND);
        }
        boolean franchiseValide = d.franchise() != null && d.franchise().signum() >= 0
                && (!positif(d.plafond()) || d.franchise().compareTo(d.plafond()) < 0);
        if (!franchiseValide) {
            erreurs.put("franchise", FRANCHISE);
        }
        if (!positif(d.tarifAnnuel())) {
            erreurs.put("tarifAnnuel", TARIF);
        }
        return erreurs;
    }

    private static boolean positif(BigDecimal montant) {
        return montant != null && montant.signum() > 0;
    }
}
