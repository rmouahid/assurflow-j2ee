package com.assurflow.service.dto;

import com.assurflow.model.FrequencePaiement;
import java.time.LocalDate;
import java.util.Set;

/**
 * Données d'une création de contrat : demande de souscription du client ou
 * contrat créé par un agent. Lues par la servlet, vérifiées par son validateur,
 * puis par {@code ContratService.creer} pour les règles métier.
 *
 * @param clientId          client titulaire du contrat
 * @param typeAssuranceId   type d'assurance choisi
 * @param garantieIds       garanties choisies parmi celles disponibles pour ce type
 * @param dateDebut         date de début du contrat
 * @param dateFin           date de fin ; {@code null} pour la durée par défaut d'un an
 * @param frequencePaiement fréquence des échéances
 */
public record ContratDemande(
        Long clientId,
        Long typeAssuranceId,
        Set<Long> garantieIds,
        LocalDate dateDebut,
        LocalDate dateFin,
        FrequencePaiement frequencePaiement) {
}
