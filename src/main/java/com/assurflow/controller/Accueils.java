package com.assurflow.controller;

import com.assurflow.model.Role;

/**
 * Page d'accueil de chaque rôle et destination d'une connexion réussie.
 */
public final class Accueils {

    private Accueils() {
    }

    /** Renvoie le chemin de l'accueil du rôle, relatif à la racine de l'application. */
    public static String cheminAccueil(Role role) {
        return switch (role) {
            case CLIENT -> "/client/accueil";
            case AGENT -> "/agent/accueil";
            case ADMIN -> "/admin/accueil";
        };
    }

    /**
     * Choisit où envoyer l'utilisateur qui vient de se connecter : la page qu'il
     * demandait avant d'être renvoyé vers la connexion, si elle est mémorisée et
     * sûre, sinon l'accueil de son rôle.
     *
     * <p>Seul un chemin de l'application est accepté ({@code /client/contrats?page=2}) :
     * ni adresse complète, ni {@code //hote}, ni {@code \}, ni saut de ligne.
     *
     * @param memorise valeur de l'attribut de session {@code apresConnexion}, ou {@code null}
     */
    public static String destinationApresConnexion(String memorise, Role role) {
        if (cheminSur(memorise)) {
            return memorise;
        }
        return cheminAccueil(role);
    }

    private static boolean cheminSur(String chemin) {
        return chemin != null
                && chemin.startsWith("/")
                && !chemin.startsWith("//")
                && chemin.chars().noneMatch(c -> c == '\\' || c == '\r' || c == '\n');
    }
}
