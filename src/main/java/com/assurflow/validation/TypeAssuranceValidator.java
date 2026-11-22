package com.assurflow.validation;

import com.assurflow.service.dto.TypeAssuranceDemande;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Règles de saisie du formulaire d'un type d'assurance. L'unicité du code et l'état
 * des garanties sont vérifiés ensuite par {@code TypeAssuranceService}, qui seul
 * peut interroger la base.
 */
public class TypeAssuranceValidator {

    static final String CODE = "Le code doit contenir de 2 à 30 lettres majuscules ou « _ ».";
    static final String NOM = "Le nom est obligatoire.";
    static final String PRIX_BASE = "Le prix de base doit être positif.";
    static final String GARANTIES = "Choisissez au moins une garantie.";

    private static final Pattern FORMAT_CODE = Pattern.compile("^[A-Z_]{2,30}$");
    private static final int NOM_MAX = 100;

    /**
     * Valide la demande ; renvoie les erreurs par nom de champ ({@code code}, {@code nom},
     * {@code prixBase}, {@code garanties}), dans l'ordre du formulaire. Vide si tout est valide.
     */
    public Map<String, String> valider(TypeAssuranceDemande d) {
        Map<String, String> erreurs = new LinkedHashMap<>();
        if (d.code() == null || !FORMAT_CODE.matcher(d.code()).matches()) {
            erreurs.put("code", CODE);
        }
        if (d.nom() == null || d.nom().isBlank() || d.nom().length() > NOM_MAX) {
            erreurs.put("nom", NOM);
        }
        if (d.prixBase() == null || d.prixBase().signum() <= 0) {
            erreurs.put("prixBase", PRIX_BASE);
        }
        if (d.garantieIds() == null || d.garantieIds().isEmpty()) {
            erreurs.put("garanties", GARANTIES);
        }
        return erreurs;
    }
}
