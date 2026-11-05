package com.assurflow.service.dto;

import java.time.LocalDate;

/**
 * Données du formulaire d'inscription d'un client, lues par la servlet et
 * vérifiées par {@code InscriptionValidator} avant d'atteindre le service.
 *
 * @param dateNaissance {@code null} si la date saisie est absente ou illisible
 */
public record InscriptionDemande(
        String email,
        String motDePasse,
        String nom,
        String prenom,
        String telephone,
        String adresse,
        String codePostal,
        String ville,
        LocalDate dateNaissance) {
}
