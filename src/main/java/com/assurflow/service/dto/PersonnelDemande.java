package com.assurflow.service.dto;

import com.assurflow.model.Role;

/**
 * Saisie du formulaire « Nouveau compte » de l'administrateur : un compte agent ou admin.
 * Les valeurs sont vérifiées par {@code PersonnelValidator}.
 */
public record PersonnelDemande(String email, String nom, String prenom, String telephone, Role role,
                               String motDePasse) {
}
