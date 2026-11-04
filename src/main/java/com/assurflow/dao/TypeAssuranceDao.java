package com.assurflow.dao;

import com.assurflow.model.TypeAssurance;
import java.util.List;
import java.util.Optional;

/**
 * Accès aux types d'assurance du catalogue.
 */
public class TypeAssuranceDao extends HibernateGenericDao<TypeAssurance> {

    public TypeAssuranceDao() {
        super(TypeAssurance.class);
    }

    /** Renvoie les types actifs, triés par nom. */
    public List<TypeAssurance> findActifs() {
        return em().createQuery(
                        "SELECT t FROM TypeAssurance t WHERE t.actif = TRUE ORDER BY t.nom", TypeAssurance.class)
                .getResultList();
    }

    /** Renvoie le type de code {@code code} ({@code AUTO}, {@code HABITATION}…). */
    public Optional<TypeAssurance> findByCode(String code) {
        if (code == null) {
            return Optional.empty();
        }
        return em().createQuery("SELECT t FROM TypeAssurance t WHERE t.code = :code", TypeAssurance.class)
                .setParameter("code", code)
                .getResultStream()
                .findFirst();
    }

    /**
     * Renvoie le type d'identifiant {@code id} avec ses garanties disponibles déjà
     * chargées : elles restent lisibles dans la JSP, après la fin de la transaction.
     */
    public Optional<TypeAssurance> findAvecGaranties(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return em().createQuery(
                        "SELECT DISTINCT t FROM TypeAssurance t LEFT JOIN FETCH t.garantiesDisponibles"
                                + " WHERE t.id = :id",
                        TypeAssurance.class)
                .setParameter("id", id)
                .getResultStream()
                .findFirst();
    }
}
