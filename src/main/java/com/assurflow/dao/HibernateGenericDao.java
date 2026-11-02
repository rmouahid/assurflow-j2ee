package com.assurflow.dao;

import com.assurflow.model.BaseEntity;
import com.assurflow.util.JpaUtil;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Optional;

/**
 * Implémentation JPQL de {@link GenericDao}, sur l'{@code EntityManager} de la
 * requête ({@link JpaUtil#em()}). Les DAO métier en héritent :
 *
 * <pre>{@code
 * public class ClientDao extends HibernateGenericDao<Client> {
 *     public ClientDao() { super(Client.class); }
 * }
 * }</pre>
 *
 * @param <T> type d'entité géré
 */
public abstract class HibernateGenericDao<T extends BaseEntity> implements GenericDao<T> {

    private final Class<T> type;

    protected HibernateGenericDao(Class<T> type) {
        this.type = type;
    }

    /** L'{@code EntityManager} de la requête en cours. */
    protected EntityManager em() {
        return JpaUtil.em();
    }

    /** Nom JPQL de l'entité, à utiliser dans les requêtes des sous-classes. */
    protected String entite() {
        return em().getMetamodel().entity(type).getName();
    }

    @Override
    public Optional<T> findById(Long id) {
        return id == null ? Optional.empty() : Optional.ofNullable(em().find(type, id));
    }

    @Override
    public List<T> findAll() {
        return em().createQuery("SELECT e FROM " + entite() + " e ORDER BY e.id", type).getResultList();
    }

    @Override
    public List<T> findPage(int page, int taille) {
        if (page < 0 || taille <= 0) {
            throw new IllegalArgumentException("page >= 0 et taille > 0 attendus : " + page + ", " + taille);
        }
        return em().createQuery("SELECT e FROM " + entite() + " e ORDER BY e.id", type)
                .setFirstResult(page * taille)
                .setMaxResults(taille)
                .getResultList();
    }

    @Override
    public long count() {
        return em().createQuery("SELECT COUNT(e) FROM " + entite() + " e", Long.class).getSingleResult();
    }

    @Override
    public T save(T entite) {
        if (entite.getId() == null) {
            em().persist(entite);
            return entite;
        }
        return em().merge(entite);
    }

    @Override
    public void delete(T entite) {
        EntityManager em = em();
        em.remove(em.contains(entite) ? entite : em.merge(entite));
    }

    /**
     * Valeur suivante d'une séquence PostgreSQL, pour la numérotation
     * ({@code CLI-…}, {@code CTR-…}).
     */
    protected Long nextval(String sequence) {
        Number valeur = (Number) em().createNativeQuery("SELECT nextval(:seq)")
                .setParameter("seq", sequence)
                .getSingleResult();
        return valeur.longValue();
    }
}
