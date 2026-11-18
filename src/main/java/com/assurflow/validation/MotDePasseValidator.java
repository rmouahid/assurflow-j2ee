package com.assurflow.validation;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Règles du formulaire « Changer mon mot de passe » (conception, 7.1). Le nouveau mot de
 * passe suit la même règle, avec le même message, qu'à l'inscription. L'exactitude de
 * l'ancien mot de passe demande la base : elle est vérifiée par {@code CompteService}.
 */
public class MotDePasseValidator {

    static final String ANCIEN_OBLIGATOIRE = "L'ancien mot de passe est obligatoire.";
    static final String NOUVEAU_IDENTIQUE = "Le nouveau mot de passe doit être différent de l'ancien.";

    /**
     * Valide les trois champs ; renvoie les erreurs par nom de champ ({@code ancien},
     * {@code nouveau}, {@code confirmation}), dans l'ordre du formulaire. Vide si tout est valide.
     */
    public Map<String, String> valider(String ancien, String nouveau, String confirmation) {
        Map<String, String> erreurs = new LinkedHashMap<>();

        if (ancien == null || ancien.isEmpty()) {
            erreurs.put("ancien", ANCIEN_OBLIGATOIRE);
        }
        if (!InscriptionValidator.motDePasseValide(nouveau)) {
            erreurs.put("nouveau", InscriptionValidator.MOT_DE_PASSE);
        } else if (nouveau.equals(ancien)) {
            erreurs.put("nouveau", NOUVEAU_IDENTIQUE);
        }
        if (nouveau != null && !nouveau.equals(confirmation)) {
            erreurs.put("confirmation", InscriptionValidator.CONFIRMATION);
        }
        return erreurs;
    }
}
