package com.assurflow.validation;

import com.assurflow.model.Role;
import com.assurflow.service.dto.PersonnelDemande;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Règles du formulaire « Nouveau compte » de l'admin. E-mail, nom, prénom, téléphone et
 * mot de passe : mêmes règles et mêmes messages qu'à l'inscription. L'unicité de l'e-mail
 * demande la base, elle est vérifiée par la servlet.
 */
public class PersonnelValidator {

    static final String ROLE = "Le rôle choisi n'est pas valide.";

    /** Erreurs par nom de champ, dans l'ordre du formulaire ; vide si tout est bon. */
    public Map<String, String> valider(PersonnelDemande d) {
        Map<String, String> erreurs = new LinkedHashMap<>();

        if (vide(d.email())) {
            erreurs.put("email", InscriptionValidator.EMAIL_OBLIGATOIRE);
        } else if (d.email().length() > 255 || !InscriptionValidator.FORMAT_EMAIL.matcher(d.email()).matches()) {
            erreurs.put("email", InscriptionValidator.EMAIL_INVALIDE);
        }
        if (!InscriptionValidator.motDePasseValide(d.motDePasse())) {
            erreurs.put("motDePasse", InscriptionValidator.MOT_DE_PASSE);
        }
        if (vide(d.prenom()) || d.prenom().length() > 100) {
            erreurs.put("prenom", InscriptionValidator.PRENOM);
        }
        if (vide(d.nom()) || d.nom().length() > 100) {
            erreurs.put("nom", InscriptionValidator.NOM);
        }
        if (!vide(d.telephone()) && !InscriptionValidator.FORMAT_TELEPHONE.matcher(d.telephone()).matches()) {
            erreurs.put("telephone", InscriptionValidator.TELEPHONE);
        }
        // un client s'inscrit lui-même : l'admin ne crée que des agents et des admins
        if (d.role() != Role.AGENT && d.role() != Role.ADMIN) {
            erreurs.put("role", ROLE);
        }
        return erreurs;
    }

    private static boolean vide(String valeur) {
        return valeur == null || valeur.isBlank();
    }
}
