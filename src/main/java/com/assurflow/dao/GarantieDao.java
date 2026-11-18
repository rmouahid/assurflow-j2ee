package com.assurflow.dao;

import com.assurflow.model.Garantie;
import java.util.List;
import java.util.Optional;

/**
 * Accès aux garanties du catalogue.
 */
public class GarantieDao extends HibernateGenericDao<Garantie> {

    public GarantieDao() {
        super(Garantie.class);
    }

    /** Renvoie les garanties actives, triées par nom. */
    public List<Garantie> findActives() {
        return em().createQuery("SELECT g FROM Garantie g WHERE g.actif = TRUE ORDER BY g.nom", Garantie.class)
                .getResultList();
    }

    /** Renvoie la garantie de code {@code code} ({@code VOL}, {@code INCENDIE}…). */
    public Optional<Garantie> findByCode(String code) {
        if (code == null) {
            return Optional.empty();
        }
        return em().createQuery("SELECT g FROM Garantie g WHERE g.code = :code", Garantie.class)
                .setParameter("code", code)
                .getResultStream()
                .findFirst();
    }

    /** Indique si au moins un contrat comporte la garantie {@code garantieId}. */
    public boolean isUtilisee(Long garantieId) {
        if (garantieId == null) {
            return false;
        }
        return em().createQuery(
                        "SELECT COUNT(c) FROM Contrat c JOIN c.garanties g WHERE g.id = :garantieId", Long.class)
                .setParameter("garantieId", garantieId)
                .getSingleResult() > 0;
    }

    /**
     * Retire la garantie {@code garantieId} des garanties disponibles de tous les
     * types d'assurance ; à faire avant de la supprimer.
     */
    public void retirerDesTypes(Long garantieId) {
        em().createNativeQuery("DELETE FROM type_assurance_garantie WHERE garantie_id = :garantieId")
                .setParameter("garantieId", garantieId)
                .executeUpdate();
    }
}
