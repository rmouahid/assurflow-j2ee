package com.assurflow.dao;

import com.assurflow.model.Client;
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

    /** Renvoie le prochain numéro client : {@code CLI-000001}, puis {@code CLI-000002}… */
    public String nextNumero() {
        return formater(nextval(SEQUENCE_NUMERO));
    }

    static String formater(long valeur) {
        return String.format("CLI-%06d", valeur);
    }
}
