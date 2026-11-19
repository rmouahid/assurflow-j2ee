package com.assurflow.dao;

import com.assurflow.model.Role;
import com.assurflow.model.Utilisateur;
import jakarta.persistence.TypedQuery;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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

    /**
     * Page {@code page} (à partir de 0) des utilisateurs qui correspondent aux filtres,
     * triés par nom puis prénom. Les trois filtres sont facultatifs ({@code null} = pas de filtre).
     */
    public List<Utilisateur> rechercher(String texte, Role role, Boolean actif, int page, int taille) {
        Map<String, Object> params = new HashMap<>();
        TypedQuery<Utilisateur> requete = em().createQuery(
                "SELECT u FROM Utilisateur u" + where(texte, role, actif, params)
                        + " ORDER BY u.nom, u.prenom, u.id",
                Utilisateur.class);
        params.forEach(requete::setParameter);
        return requete
                .setFirstResult(page * taille)
                .setMaxResults(taille)
                .getResultList();
    }

    /** Nombre d'utilisateurs avec les mêmes filtres que {@link #rechercher}, pour la pagination. */
    public long compter(String texte, Role role, Boolean actif) {
        Map<String, Object> params = new HashMap<>();
        TypedQuery<Long> requete = em().createQuery(
                "SELECT COUNT(u) FROM Utilisateur u" + where(texte, role, actif, params), Long.class);
        params.forEach(requete::setParameter);
        return requete.getSingleResult();
    }

    /**
     * Clause WHERE des filtres renseignés (vide s'il n'y en a aucun) ; remplit {@code params}.
     * Le texte saisi passe toujours par un paramètre, jamais directement dans la requête.
     */
    static String where(String texte, Role role, Boolean actif, Map<String, Object> params) {
        List<String> conditions = new ArrayList<>();
        if (texte != null && !texte.isBlank()) {
            conditions.add("(LOWER(u.nom) LIKE :texte OR LOWER(u.prenom) LIKE :texte"
                    + " OR LOWER(u.email) LIKE :texte)");
            params.put("texte", "%" + texte.trim().toLowerCase() + "%");
        }
        if (role != null) {
            conditions.add("u.role = :role");
            params.put("role", role);
        }
        if (actif != null) {
            conditions.add("u.actif = :actif");
            params.put("actif", actif);
        }
        return conditions.isEmpty() ? "" : " WHERE " + String.join(" AND ", conditions);
    }
}
