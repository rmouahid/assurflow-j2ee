package com.assurflow.validation;

import com.assurflow.model.FrequencePaiement;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Règles de saisie du formulaire de demande de souscription d'un client.
 * Les règles métier (garanties du type, garanties actives…) sont vérifiées
 * ensuite par {@code ContratService}.
 */
public class ContratValidator {

    static final String GARANTIES = "Choisissez au moins une garantie.";
    static final String DATE_DEBUT = "La date de début doit être aujourd'hui ou plus tard.";
    static final String FREQUENCE = "Choisissez une fréquence de paiement.";

    /**
     * Valide la saisie ; renvoie les erreurs par nom de champ ({@code garanties},
     * {@code dateDebut}, {@code frequencePaiement}). Vide si tout est valide.
     *
     * @param dateDebut  {@code null} si la date saisie est absente ou illisible
     * @param frequence  {@code null} si la valeur saisie n'est pas une fréquence connue
     */
    public Map<String, String> valider(Set<Long> garantieIds, LocalDate dateDebut, FrequencePaiement frequence) {
        return valider(garantieIds, dateDebut, frequence, LocalDate.now());
    }

    Map<String, String> valider(Set<Long> garantieIds, LocalDate dateDebut, FrequencePaiement frequence,
                                LocalDate aujourdhui) {
        Map<String, String> erreurs = new LinkedHashMap<>();
        if (garantieIds == null || garantieIds.isEmpty()) {
            erreurs.put("garanties", GARANTIES);
        }
        if (dateDebut == null || dateDebut.isBefore(aujourdhui)) {
            erreurs.put("dateDebut", DATE_DEBUT);
        }
        if (frequence == null) {
            erreurs.put("frequencePaiement", FREQUENCE);
        }
        return erreurs;
    }
}
