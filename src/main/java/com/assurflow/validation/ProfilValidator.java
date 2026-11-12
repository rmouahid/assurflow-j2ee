package com.assurflow.validation;

import com.assurflow.service.dto.ProfilDemande;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Règles du formulaire « Mon profil » d'un client : les mêmes champs et les mêmes
 * messages que l'inscription, sans l'e-mail ni le mot de passe, qui ne se modifient pas ici.
 * Les règles sont celles de {@link InscriptionValidator#validerIdentiteEtAdresse}.
 */
public class ProfilValidator {

    /**
     * Valide la demande ; renvoie les erreurs par nom de champ ({@code nom}, {@code adresse}…),
     * dans l'ordre du formulaire. Vide si tout est valide.
     */
    public Map<String, String> valider(ProfilDemande d) {
        return valider(d, LocalDate.now());
    }

    Map<String, String> valider(ProfilDemande d, LocalDate aujourdhui) {
        Map<String, String> erreurs = new LinkedHashMap<>();
        InscriptionValidator.validerIdentiteEtAdresse(erreurs, d.nom(), d.prenom(), d.telephone(),
                d.adresse(), d.codePostal(), d.ville(), d.dateNaissance(), aujourdhui);
        return erreurs;
    }
}
