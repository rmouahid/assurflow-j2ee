package com.assurflow.service.dto;

import java.time.LocalDate;

/**
 * Données du formulaire « Mon profil » d'un client, lues par la servlet et
 * vérifiées par {@code ProfilValidator} avant d'atteindre le service.
 *
 * <p>Il n'y a volontairement ni e-mail ni mot de passe : un client ne les modifie pas ici.
 *
 * @param dateNaissance {@code null} si la date saisie est absente ou illisible
 */
public record ProfilDemande(
        String nom,
        String prenom,
        String telephone,
        String adresse,
        String codePostal,
        String ville,
        LocalDate dateNaissance) {
}
