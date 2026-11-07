package com.assurflow.validation;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Règles du formulaire de connexion : les deux champs sont obligatoires.
 * Que l'e-mail existe et que le mot de passe soit bon est vérifié par {@code CompteService}.
 */
public class ConnexionValidator {

    static final String EMAIL_OBLIGATOIRE = "L'e-mail est obligatoire.";
    static final String MOT_DE_PASSE_OBLIGATOIRE = "Le mot de passe est obligatoire.";

    /**
     * Renvoie les erreurs par nom de champ ({@code email}, {@code motDePasse}),
     * dans l'ordre du formulaire. Vide si les deux champs sont renseignés.
     */
    public Map<String, String> valider(String email, String motDePasse) {
        Map<String, String> erreurs = new LinkedHashMap<>();
        if (email == null || email.isBlank()) {
            erreurs.put("email", EMAIL_OBLIGATOIRE);
        }
        if (motDePasse == null || motDePasse.isEmpty()) {
            erreurs.put("motDePasse", MOT_DE_PASSE_OBLIGATOIRE);
        }
        return erreurs;
    }
}
