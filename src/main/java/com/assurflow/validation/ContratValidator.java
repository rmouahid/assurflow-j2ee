package com.assurflow.validation;

import com.assurflow.model.FrequencePaiement;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Règles de saisie des formulaires de contrat : demande de souscription du client
 * ({@link #valider}) et création par un agent ({@link #validerAgent}).
 * Les règles métier (garanties du type, garanties actives…) sont vérifiées
 * ensuite par {@code ContratService}.
 */
public class ContratValidator {

    static final String GARANTIES = "Choisissez au moins une garantie.";
    static final String DATE_DEBUT = "La date de début doit être aujourd'hui ou plus tard.";
    static final String FREQUENCE = "Choisissez une fréquence de paiement.";
    static final String NUMERO_CLIENT = "Saisissez le numéro client (CLI-…).";
    static final String TYPE = "Choisissez un type d'assurance.";
    static final String DATE_DEBUT_OBLIGATOIRE = "La date de début est obligatoire.";
    static final String DATE_FIN_ILLISIBLE = "La date de fin n'est pas une date valide.";
    static final String DATE_FIN_AVANT_DEBUT = "La date de fin doit être après la date de début.";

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

    /**
     * Valide le formulaire de création par un agent ; renvoie les erreurs par nom de
     * champ ({@code numeroClient}, {@code type}, {@code garanties}, {@code dateDebut},
     * {@code dateFin}, {@code frequencePaiement}). Vide si tout est valide.
     * Contrairement au client, l'agent peut saisir une date de début passée
     * (régularisation) ; la date de fin est facultative mais doit être après le début.
     *
     * @param dateFin       {@code null} si absente ou illisible
     * @param dateFinSaisie texte saisi pour la date de fin, pour distinguer « absente »
     *                      (durée d'un an par défaut) de « illisible » (erreur)
     */
    public Map<String, String> validerAgent(String numeroClient, Long typeId, Set<Long> garantieIds,
                                            LocalDate dateDebut, LocalDate dateFin, String dateFinSaisie,
                                            FrequencePaiement frequence) {
        Map<String, String> erreurs = new LinkedHashMap<>();
        if (numeroClient == null || numeroClient.isBlank()) {
            erreurs.put("numeroClient", NUMERO_CLIENT);
        }
        if (typeId == null) {
            erreurs.put("type", TYPE);
        }
        if (garantieIds == null || garantieIds.isEmpty()) {
            erreurs.put("garanties", GARANTIES);
        }
        if (dateDebut == null) {
            erreurs.put("dateDebut", DATE_DEBUT_OBLIGATOIRE);
        }
        if (dateFin == null && dateFinSaisie != null && !dateFinSaisie.isBlank()) {
            erreurs.put("dateFin", DATE_FIN_ILLISIBLE);
        } else if (dateFin != null && dateDebut != null && !dateFin.isAfter(dateDebut)) {
            erreurs.put("dateFin", DATE_FIN_AVANT_DEBUT);
        }
        if (frequence == null) {
            erreurs.put("frequencePaiement", FREQUENCE);
        }
        return erreurs;
    }

    /**
     * Valide la modification d'un contrat actif, où seules les garanties changent :
     * au moins une garantie cochée. Vide si tout est valide.
     */
    public Map<String, String> validerGaranties(Set<Long> garantieIds) {
        Map<String, String> erreurs = new LinkedHashMap<>();
        if (garantieIds == null || garantieIds.isEmpty()) {
            erreurs.put("garanties", GARANTIES);
        }
        return erreurs;
    }
}
