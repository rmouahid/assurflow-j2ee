package com.assurflow.service.dto;

import java.math.BigDecimal;
import java.util.Set;

/**
 * Données du formulaire d'un type d'assurance, lues par la servlet,
 * vérifiées par {@code TypeAssuranceValidator} puis par {@code TypeAssuranceService}.
 *
 * @param code        code unique en majuscules ({@code AUTO}, {@code ASSURANCE_ANIMAUX}…)
 * @param nom         nom affiché
 * @param description description affichée au client
 * @param prixBase    prix de base annuel ; {@code null} si absent ou illisible
 * @param garantieIds identifiants des garanties proposées pour ce type
 */
public record TypeAssuranceDemande(
        String code,
        String nom,
        String description,
        BigDecimal prixBase,
        Set<Long> garantieIds) {
}
