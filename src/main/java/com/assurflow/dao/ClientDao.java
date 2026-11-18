package com.assurflow.dao;

import com.assurflow.model.Client;
import jakarta.persistence.TypedQuery;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Accès aux profils clients et numérotation {@code CLI-000001}.
 */
public class ClientDao extends HibernateGenericDao<Client> {

    static final String SEQUENCE_NUMERO = "seq_numero_client";

    public ClientDao() {
        super(Client.class);
    }

    /** Renvoie le profil client de l'utilisateur d'identifiant {@code id}. */
    public Optional<Client> findByUtilisateurId(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return em().createQuery("SELECT c FROM Client c WHERE c.utilisateur.id = :id", Client.class)
                .setParameter("id", id)
                .getResultStream()
                .findFirst();
    }

    /** Renvoie le client de numéro {@code numero} ({@code CLI-000001}). */
    public Optional<Client> findByNumero(String numero) {
        if (numero == null) {
            return Optional.empty();
        }
        return em().createQuery("SELECT c FROM Client c WHERE c.numeroClient = :numero", Client.class)
                .setParameter("numero", numero)
                .getResultStream()
                .findFirst();
    }

    /**
     * Renvoie le client {@code id} avec son utilisateur déjà chargé, pour la fiche de l'agent.
     */
    public Optional<Client> findFiche(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return em().createQuery(
                        "SELECT c FROM Client c JOIN FETCH c.utilisateur WHERE c.id = :id", Client.class)
                .setParameter("id", id)
                .getResultStream()
                .findFirst();
    }

    /**
     * Renvoie la page {@code page} (à partir de 0) des clients dont le numéro, le nom, le
     * prénom, l'e-mail ou la ville contient {@code texte} (sans tenir compte de la casse),
     * triés par nom puis prénom. Sans texte, tous les clients.
     */
    public List<Client> rechercher(String texte, int page, int taille) {
        TypedQuery<Client> requete = em().createQuery(
                "SELECT c FROM Client c JOIN FETCH c.utilisateur u"
                        + clause(texte)
                        + " ORDER BY LOWER(u.nom), LOWER(u.prenom), c.id",
                Client.class);
        parametre(requete, texte);
        return requete
                .setFirstResult(page * taille)
                .setMaxResults(taille)
                .getResultList();
    }

    /** Nombre total de clients qui correspondent au texte, pour la pagination. */
    public long compter(String texte) {
        TypedQuery<Long> requete = em().createQuery(
                "SELECT COUNT(c) FROM Client c JOIN c.utilisateur u" + clause(texte), Long.class);
        parametre(requete, texte);
        return requete.getSingleResult();
    }

    /** Clause {@code WHERE} de la recherche, vide sans texte. La saisie passe par {@code :texte}. */
    static String clause(String texte) {
        if (texte == null || texte.isBlank()) {
            return "";
        }
        return " WHERE (LOWER(c.numeroClient) LIKE :texte"
                + " OR LOWER(u.nom) LIKE :texte"
                + " OR LOWER(u.prenom) LIKE :texte"
                + " OR LOWER(u.email) LIKE :texte"
                + " OR LOWER(c.ville) LIKE :texte)";
    }

    private static void parametre(TypedQuery<?> requete, String texte) {
        if (texte != null && !texte.isBlank()) {
            requete.setParameter("texte", "%" + texte.trim().toLowerCase(Locale.ROOT) + "%");
        }
    }

    /** Renvoie le prochain numéro client : {@code CLI-000001}, puis {@code CLI-000002}… */
    public String nextNumero() {
        return formater(nextval(SEQUENCE_NUMERO));
    }

    static String formater(long valeur) {
        return String.format("CLI-%06d", valeur);
    }
}
