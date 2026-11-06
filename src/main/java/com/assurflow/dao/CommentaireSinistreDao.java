package com.assurflow.dao;

import com.assurflow.model.CommentaireSinistre;
import java.util.List;

/**
 * Accès aux commentaires des sinistres.
 */
public class CommentaireSinistreDao extends HibernateGenericDao<CommentaireSinistre> {

    public CommentaireSinistreDao() {
        super(CommentaireSinistre.class);
    }

    /**
     * Renvoie les commentaires du sinistre {@code id}, du plus ancien au plus récent.
     *
     * @param visiblesClientSeulement {@code true} pour ne garder que les commentaires
     *                                que le client a le droit de lire
     */
    public List<CommentaireSinistre> findBySinistre(Long id, boolean visiblesClientSeulement) {
        String filtreClient = visiblesClientSeulement ? " AND c.visibleClient = true" : "";
        return em().createQuery(
                        "SELECT c FROM CommentaireSinistre c WHERE c.sinistre.id = :id"
                                + filtreClient
                                + " ORDER BY c.dateCreation, c.id",
                        CommentaireSinistre.class)
                .setParameter("id", id)
                .getResultList();
    }
}
