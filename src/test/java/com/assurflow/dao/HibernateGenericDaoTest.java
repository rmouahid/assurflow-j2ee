package com.assurflow.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.assurflow.model.BaseEntity;
import com.assurflow.util.JpaUtil;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.metamodel.EntityType;
import jakarta.persistence.metamodel.Metamodel;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class HibernateGenericDaoTest {

    static class Exemple extends BaseEntity {
    }

    static class ExempleDao extends HibernateGenericDao<Exemple> {
        ExempleDao() {
            super(Exemple.class);
        }

        Long numero() {
            return nextval("seq_exemple");
        }
    }

    private final EntityManager em = mock(EntityManager.class);
    private final ExempleDao dao = new ExempleDao();

    @BeforeEach
    @SuppressWarnings("unchecked")
    void lier() {
        Metamodel metamodel = mock(Metamodel.class);
        EntityType<Exemple> entityType = mock(EntityType.class);
        when(em.getMetamodel()).thenReturn(metamodel);
        when(metamodel.entity(Exemple.class)).thenReturn(entityType);
        when(entityType.getName()).thenReturn("Exemple");
        JpaUtil.bind(em);
    }

    @AfterEach
    void delier() {
        JpaUtil.unbind();
    }

    @Test
    void saveDUneNouvelleEntiteFaitUnPersist() {
        Exemple nouvelle = new Exemple();

        assertSame(nouvelle, dao.save(nouvelle));
        verify(em).persist(nouvelle);
        verify(em, never()).merge(nouvelle);
    }

    @Test
    void saveDUneEntiteExistanteFaitUnMerge() {
        Exemple existante = new Exemple();
        existante.setId(7L);
        Exemple geree = new Exemple();
        when(em.merge(existante)).thenReturn(geree);

        assertSame(geree, dao.save(existante));
        verify(em, never()).persist(existante);
    }

    @Test
    @SuppressWarnings("unchecked")
    void findPageCalculeLeDecalage() {
        TypedQuery<Exemple> requete = mock(TypedQuery.class, RETURNS_SELF);
        when(em.createQuery("SELECT e FROM Exemple e ORDER BY e.id", Exemple.class)).thenReturn(requete);
        when(requete.getResultList()).thenReturn(List.of());

        dao.findPage(2, 20);

        verify(requete).setFirstResult(40);
        verify(requete).setMaxResults(20);
    }

    @Test
    void findPageRefuseUnePageNegative() {
        assertThrows(IllegalArgumentException.class, () -> dao.findPage(-1, 20));
        assertThrows(IllegalArgumentException.class, () -> dao.findPage(0, 0));
    }

    @Test
    void findByIdNullNInterrogePasLaBase() {
        assertTrue(dao.findById(null).isEmpty());
        verify(em, never()).find(eq(Exemple.class), any());
    }

    @Test
    void nextvalLitLaSequence() {
        Query requete = mock(Query.class, RETURNS_SELF);
        when(em.createNativeQuery("SELECT nextval(:seq)")).thenReturn(requete);
        when(requete.getSingleResult()).thenReturn(42L);

        assertEquals(42L, dao.numero());
        verify(requete).setParameter("seq", "seq_exemple");
    }

    @Test
    void aucuneTransactionOuverteParLeDao() {
        dao.save(new Exemple());
        verify(em, never()).getTransaction();
    }

    @Test
    void egaliteFondeeSurLIdentifiant() {
        Exemple a = new Exemple();
        Exemple b = new Exemple();
        assertNotEquals(a, b);
        assertEquals(a, a);

        a.setId(1L);
        b.setId(1L);
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());

        b.setId(2L);
        assertNotEquals(a, b);
    }

    @Test
    void lHashCodeNeChangePasAuPersist() {
        Exemple e = new Exemple();
        int avant = e.hashCode();
        e.setId(99L);
        assertEquals(avant, e.hashCode());
    }
}
