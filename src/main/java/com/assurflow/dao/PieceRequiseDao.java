package com.assurflow.dao;

import com.assurflow.model.PieceRequise;
import com.assurflow.model.TypeSinistre;
import java.util.List;

/**
 * Accès au référentiel des documents à fournir pour un type de sinistre.
 */
public class PieceRequiseDao extends HibernateGenericDao<PieceRequise> {

    public PieceRequiseDao() {
        super(PieceRequise.class);
    }

    /** Renvoie les documents à fournir pour un sinistre de type {@code type}, dans l'ordre du référentiel. */
    public List<PieceRequise> findByType(TypeSinistre type) {
        return em().createQuery(
                        "SELECT p FROM PieceRequise p WHERE p.typeSinistre = :type ORDER BY p.id",
                        PieceRequise.class)
                .setParameter("type", type)
                .getResultList();
    }
}
