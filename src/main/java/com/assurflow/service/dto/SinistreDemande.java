package com.assurflow.service.dto;

import com.assurflow.model.TypeSinistre;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Saisie de la déclaration d'un sinistre par un client. Les champs sont vérifiés par
 * {@code SinistreValidator}, les règles liées au contrat par {@code SinistreService}.
 */
public record SinistreDemande(Long contratId, Long garantieId, TypeSinistre typeSinistre,
                              LocalDate dateSurvenance, BigDecimal montantEstime, String description) {
}
