package com.assurflow.filter;

import com.assurflow.model.Role;

/**
 * Qui a le droit d'ouvrir quel espace : {@code /client} pour les clients,
 * {@code /agent} pour les agents et les administrateurs, {@code /admin} pour
 * les administrateurs. Tout le reste est public. Pas de serveur nécessaire : la
 * règle se teste telle quelle.
 */
public final class ControleAcces {

    private ControleAcces() {
    }

    /**
     * Indique si un utilisateur de rôle {@code role} peut ouvrir {@code chemin}.
     *
     * @param chemin chemin décodé et normalisé, sans le chemin de l'application
     *               ({@code /agent/contrats}) ; l'espace lui-même ({@code /agent}) est protégé aussi
     * @param role   rôle de l'utilisateur connecté
     */
    public static boolean autorise(String chemin, Role role) {
        if (chemin == null) {
            return false;
        }
        if (dans(chemin, "/client")) {
            return role == Role.CLIENT;
        }
        if (dans(chemin, "/agent")) {
            return role == Role.AGENT || role == Role.ADMIN;
        }
        if (dans(chemin, "/admin")) {
            return role == Role.ADMIN;
        }
        return true;
    }

    /** Vrai pour {@code espace} lui-même et pour tout ce qui est dessous, mais pas pour {@code /clientele}. */
    private static boolean dans(String chemin, String espace) {
        return chemin.equals(espace) || chemin.startsWith(espace + "/");
    }
}
