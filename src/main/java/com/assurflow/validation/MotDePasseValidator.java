package com.assurflow.validation;

import java.util.LinkedHashMap;
import java.util.Map;

public class MotDePasseValidator {

    static final String ANCIEN_OBLIGATOIRE = "L'ancien mot de passe est obligatoire.";
    static final String NOUVEAU_IDENTIQUE = "Le nouveau mot de passe doit être différent de l'ancien.";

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
