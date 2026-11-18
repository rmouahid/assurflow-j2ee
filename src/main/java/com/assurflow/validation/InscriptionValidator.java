package com.assurflow.validation;

import com.assurflow.service.dto.InscriptionDemande;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Règles du formulaire d'inscription (issue « un visiteur peut créer un compte client »).
 * L'unicité de l'e-mail demande la base : elle est vérifiée par la servlet.
 */
public class InscriptionValidator {

    static final String EMAIL_OBLIGATOIRE = "L'e-mail est obligatoire.";
    static final String EMAIL_INVALIDE = "L'e-mail n'est pas valide.";
    static final String MOT_DE_PASSE =
            "Le mot de passe doit contenir au moins 8 caractères, dont une lettre et un chiffre.";
    static final String CONFIRMATION = "Les mots de passe ne correspondent pas.";
    static final String NOM = "Le nom est obligatoire.";
    static final String PRENOM = "Le prénom est obligatoire.";
    static final String TELEPHONE = "Le numéro de téléphone n'est pas valide.";
    static final String ADRESSE = "L'adresse est obligatoire.";
    static final String CODE_POSTAL = "Le code postal doit contenir 5 chiffres.";
    static final String VILLE = "La ville est obligatoire.";
    static final String DATE_NAISSANCE = "La date de naissance n'est pas valide.";
    static final String MAJEUR = "Vous devez avoir au moins 18 ans.";

    private static final Pattern FORMAT_EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern LETTRE = Pattern.compile("\\p{L}");
    private static final Pattern CHIFFRE = Pattern.compile("\\d");
    private static final Pattern FORMAT_TELEPHONE = Pattern.compile("^[0-9 +.-]{6,20}$");
    private static final Pattern FORMAT_CODE_POSTAL = Pattern.compile("^[0-9]{5}$");

    /**
     * Valide la demande ; renvoie les erreurs par nom de champ ({@code email},
     * {@code confirmation}…), dans l'ordre du formulaire. Vide si tout est valide.
     */
    public Map<String, String> valider(InscriptionDemande d, String confirmation) {
        return valider(d, confirmation, LocalDate.now());
    }

    Map<String, String> valider(InscriptionDemande d, String confirmation, LocalDate aujourdhui) {
        Map<String, String> erreurs = new LinkedHashMap<>();

        if (vide(d.email())) {
            erreurs.put("email", EMAIL_OBLIGATOIRE);
        } else if (d.email().length() > 255 || !FORMAT_EMAIL.matcher(d.email()).matches()) {
            erreurs.put("email", EMAIL_INVALIDE);
        }

        String motDePasse = d.motDePasse();
        if (!motDePasseValide(motDePasse)) {
            erreurs.put("motDePasse", MOT_DE_PASSE);
        }
        if (motDePasse != null && !motDePasse.equals(confirmation)) {
            erreurs.put("confirmation", CONFIRMATION);
        }

        validerIdentiteEtAdresse(erreurs, d.nom(), d.prenom(), d.telephone(), d.adresse(),
                d.codePostal(), d.ville(), d.dateNaissance(), aujourdhui);
        return erreurs;
    }

    /**
     * Règles de l'identité et de l'adresse, communes à l'inscription et à « Mon profil »
     * ({@code ProfilValidator}) : mêmes champs, mêmes messages. Ajoute les erreurs à
     * {@code erreurs} dans l'ordre du formulaire : nom, prénom, téléphone, adresse, code
     * postal, ville, date de naissance.
     */
    static void validerIdentiteEtAdresse(Map<String, String> erreurs, String nom, String prenom,
                                         String telephone, String adresse, String codePostal,
                                         String ville, LocalDate naissance, LocalDate aujourdhui) {
        if (vide(nom) || nom.length() > 100) {
            erreurs.put("nom", NOM);
        }
        if (vide(prenom) || prenom.length() > 100) {
            erreurs.put("prenom", PRENOM);
        }
        if (!vide(telephone) && !FORMAT_TELEPHONE.matcher(telephone).matches()) {
            erreurs.put("telephone", TELEPHONE);
        }
        if (vide(adresse) || adresse.length() > 255) {
            erreurs.put("adresse", ADRESSE);
        }
        if (codePostal == null || !FORMAT_CODE_POSTAL.matcher(codePostal).matches()) {
            erreurs.put("codePostal", CODE_POSTAL);
        }
        if (vide(ville) || ville.length() > 100) {
            erreurs.put("ville", VILLE);
        }

        if (naissance == null || naissance.isAfter(aujourdhui)) {
            erreurs.put("dateNaissance", DATE_NAISSANCE);
        } else if (naissance.plusYears(18).isAfter(aujourdhui)) {
            erreurs.put("dateNaissance", MAJEUR);
        }
    }

    /**
     * Règle du mot de passe, commune à l'inscription et au changement de mot de passe
     * ({@code MotDePasseValidator}) : au moins 8 caractères, dont une lettre et un chiffre.
     */
    static boolean motDePasseValide(String motDePasse) {
        return motDePasse != null && motDePasse.length() >= 8
                && LETTRE.matcher(motDePasse).find() && CHIFFRE.matcher(motDePasse).find();
    }

    private static boolean vide(String valeur) {
        return valeur == null || valeur.isBlank();
    }
}
