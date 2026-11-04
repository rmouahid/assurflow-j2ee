package com.assurflow.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.assurflow.model.Garantie;
import com.assurflow.model.TypeAssurance;
import com.assurflow.util.JpaUtil;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CatalogueDaoTest {

    private final EntityManager em = mock(EntityManager.class);
    private final TypeAssuranceDao types = new TypeAssuranceDao();
    private final GarantieDao garanties = new GarantieDao();

    @BeforeEach
    void lier() {
        JpaUtil.bind(em);
    }

    @AfterEach
    void delier() {
        JpaUtil.unbind();
    }

    @Test
    @SuppressWarnings("unchecked")
    void findActifsNeGardeQueLesTypesActifsTriesParNom() {
        TypedQuery<TypeAssurance> requete = mock(TypedQuery.class, RETURNS_SELF);
        when(em.createQuery(anyString(), eq(TypeAssurance.class))).thenReturn(requete);
        when(requete.getResultList()).thenReturn(List.of());

        types.findActifs();

        verify(em).createQuery("SELECT t FROM TypeAssurance t WHERE t.actif = TRUE ORDER BY t.nom",
                TypeAssurance.class);
    }

    @Test
    @SuppressWarnings("unchecked")
    void findAvecGarantiesChargeLesGarantiesEnJoinFetch() {
        TypedQuery<TypeAssurance> requete = mock(TypedQuery.class, RETURNS_SELF);
        when(em.createQuery(anyString(), eq(TypeAssurance.class))).thenReturn(requete);
        TypeAssurance auto = new TypeAssurance();
        when(requete.getResultStream()).thenReturn(Stream.of(auto));

        assertEquals(auto, types.findAvecGaranties(4L).orElseThrow());
        verify(em).createQuery("SELECT DISTINCT t FROM TypeAssurance t LEFT JOIN FETCH t.garantiesDisponibles"
                + " WHERE t.id = :id", TypeAssurance.class);
        verify(requete).setParameter("id", 4L);
    }

    @Test
    void lesRecherchesSansCleNInterrogentPasLaBase() {
        assertTrue(types.findByCode(null).isEmpty());
        assertTrue(types.findAvecGaranties(null).isEmpty());
        assertTrue(garanties.findByCode(null).isEmpty());
        verify(em, never()).createQuery(anyString(), eq(TypeAssurance.class));
        verify(em, never()).createQuery(anyString(), eq(Garantie.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void findByCodeDesDeuxDao() {
        TypedQuery<TypeAssurance> requeteType = mock(TypedQuery.class, RETURNS_SELF);
        TypedQuery<Garantie> requeteGarantie = mock(TypedQuery.class, RETURNS_SELF);
        when(em.createQuery(anyString(), eq(TypeAssurance.class))).thenReturn(requeteType);
        when(em.createQuery(anyString(), eq(Garantie.class))).thenReturn(requeteGarantie);
        when(requeteType.getResultStream()).thenReturn(Stream.empty());
        when(requeteGarantie.getResultStream()).thenReturn(Stream.empty());

        assertTrue(types.findByCode("AUTO").isEmpty());
        assertTrue(garanties.findByCode("VOL").isEmpty());
        verify(requeteType).setParameter("code", "AUTO");
        verify(requeteGarantie).setParameter("code", "VOL");
    }

    @Test
    @SuppressWarnings("unchecked")
    void findActivesNeGardeQueLesGarantiesActivesTrieesParNom() {
        TypedQuery<Garantie> requete = mock(TypedQuery.class, RETURNS_SELF);
        when(em.createQuery(anyString(), eq(Garantie.class))).thenReturn(requete);
        when(requete.getResultList()).thenReturn(List.of());

        garanties.findActives();

        verify(em).createQuery("SELECT g FROM Garantie g WHERE g.actif = TRUE ORDER BY g.nom", Garantie.class);
    }

    @Test
    void valeursParDefautDuCatalogue() {
        Garantie garantie = new Garantie();
        assertTrue(garantie.isActif());
        assertEquals(0, garantie.getFranchise().signum());

        TypeAssurance type = new TypeAssurance();
        assertTrue(type.isActif());
        assertTrue(type.getGarantiesDisponibles().isEmpty());
    }
}
