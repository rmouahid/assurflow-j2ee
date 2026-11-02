package com.assurflow.controller;

import com.assurflow.model.Role;
import java.io.Serializable;

/**
 * Utilisateur connecté, stocké dans l'attribut de session {@code utilisateur}.
 *
 * @param clientId identifiant du client pour un utilisateur {@code CLIENT}, {@code null} sinon
 */
public record UtilisateurSession(Long id, String prenom, String nom, Role role, Long clientId)
        implements Serializable {
}
