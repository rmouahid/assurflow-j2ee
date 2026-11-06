package com.assurflow.dao;

import com.assurflow.model.PieceJustificative;

/**
 * Accès aux pièces justificatives déposées sur les sinistres. Les pièces d'un
 * sinistre se lisent par {@code SinistreDao.findDetail}.
 */
public class PieceJustificativeDao extends HibernateGenericDao<PieceJustificative> {

    public PieceJustificativeDao() {
        super(PieceJustificative.class);
    }
}
