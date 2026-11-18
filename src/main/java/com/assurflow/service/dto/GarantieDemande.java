package com.assurflow.service.dto;

import java.math.BigDecimal;

/**
 * Données du formulaire d'une garantie du catalogue, lues par la servlet,
 * vérifiées par {@code GarantieValidator} puis par {@code GarantieService}.
 *
 * @param code        code unique en majuscules ({@code VOL}, {@code BRIS_DE_GLACE}…)
 * @param nom         nom affiché
 * @param description description affichée au client
 * @param plafond     plafond d'indemnisation ; {@code null} si absent ou illisible
 * @param franchise   franchise ; {@code null} si absente ou illisible
 * @param tarifAnnuel tarif annuel ; {@code null} si absent ou illisible
 */
public record GarantieDemande(
        String code,
        String nom,
        String description,
        BigDecimal plafond,
        BigDecimal franchise,
        BigDecimal tarifAnnuel) {
}
