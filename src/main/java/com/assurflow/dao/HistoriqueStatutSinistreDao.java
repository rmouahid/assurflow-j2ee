package com.assurflow.dao;

import com.assurflow.model.HistoriqueStatutSinistre;
import java.util.List;

/**
 * Accès à l'historique des changements de statut des sinistres.
 */
public class HistoriqueStatutSinistreDao extends HibernateGenericDao<HistoriqueStatutSinistre> {

    public HistoriqueStatutSinistreDao() {
        super(HistoriqueStatutSinistre.class);
    }

    /** Renvoie les changements de statut du sinistre {@code id}, du plus ancien au plus récent. */
    public List<HistoriqueStatutSinistre> findBySinistre(Long id) {
        return em().createQuery(
                        "SELECT h FROM HistoriqueStatutSinistre h WHERE h.sinistre.id = :id"
                                + " ORDER BY h.dateChangement, h.id",
                        HistoriqueStatutSinistre.class)
                .setParameter("id", id)
                .getResultList();
    }
}
