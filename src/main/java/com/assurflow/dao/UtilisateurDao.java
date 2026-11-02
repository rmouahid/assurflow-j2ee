package com.assurflow.dao;

import com.assurflow.model.Role;
import com.assurflow.model.Utilisateur;
import java.util.List;
import java.util.Optional;

/**
 * Accès aux utilisateurs. L'e-mail est comparé sans tenir compte de la casse.
 */
public class UtilisateurDao extends HibernateGenericDao<Utilisateur> {

    public UtilisateurDao() {
        super(Utilisateur.class);
    }

    /** Renvoie l'utilisateur d'e-mail {@code email}, quelle que soit la casse. */
    public Optional<Utilisateur> findByEmail(String email) {
        if (email == null) {
            return Optional.empty();
        }
        return em().createQuery(
                        "SELECT u FROM Utilisateur u WHERE LOWER(u.email) = :email", Utilisateur.class)
                .setParameter("email", email.trim().toLowerCase())
                .getResultStream()
                .findFirst();
    }

    /** Indique si un utilisateur a déjà l'e-mail {@code email}, quelle que soit la casse. */
    public boolean existsByEmail(String email) {
        if (email == null) {
            return false;
        }
        return em().createQuery(
                        "SELECT COUNT(u) FROM Utilisateur u WHERE LOWER(u.email) = :email", Long.class)
                .setParameter("email", email.trim().toLowerCase())
                .getSingleResult() > 0;
    }

    /** Renvoie les utilisateurs de rôle {@code role}, triés par nom puis prénom. */
    public List<Utilisateur> findByRole(Role role) {
        return em().createQuery(
                        "SELECT u FROM Utilisateur u WHERE u.role = :role ORDER BY u.nom, u.prenom",
                        Utilisateur.class)
                .setParameter("role", role)
                .getResultList();
    }
}
