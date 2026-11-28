package com.assurflow.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.assurflow.dao.GarantieDao;
import com.assurflow.dao.TypeAssuranceDao;
import com.assurflow.model.Garantie;
import com.assurflow.model.TypeAssurance;
import com.assurflow.service.dto.TypeAssuranceDemande;
import com.assurflow.service.dto.TypeAssuranceLigne;
import com.assurflow.util.JpaUtil;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityTransaction;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TypeAssuranceServiceTest {

    private final TypeAssuranceDao typeDao = mock(TypeAssuranceDao.class);
    private final GarantieDao garantieDao = mock(GarantieDao.class);
    private final EntityTransaction tx = mock(EntityTransaction.class);
    private final TypeAssuranceService service = new TypeAssuranceService(typeDao, garantieDao);

    private final Garantie rc = garantie(1L, "RC", true);
    private final Garantie assistance = garantie(2L, "ASSISTANCE", true);
    private final Garantie vol = garantie(3L, "VOL", false);
    private final TypeAssurance auto = new TypeAssurance();

    private static Garantie garantie(Long id, String code, boolean actif) {
        Garantie g = new Garantie();
        g.setId(id);
        g.setCode(code);
        g.setActif(actif);
        return g;
    }

    @BeforeEach
    void preparer() {
        EntityManager em = mock(EntityManager.class);
        when(em.getTransaction()).thenReturn(tx);
        JpaUtil.bind(em);

        when(garantieDao.findById(1L)).thenReturn(Optional.of(rc));
        when(garantieDao.findById(2L)).thenReturn(Optional.of(assistance));
        when(garantieDao.findById(3L)).thenReturn(Optional.of(vol));
        auto.setId(10L);
        auto.setCode("AUTO");
        auto.setNom("Auto");
        auto.setGarantiesDisponibles(new HashSet<>(Set.of(rc, assistance, vol)));
        when(typeDao.findById(10L)).thenReturn(Optional.of(auto));
        when(typeDao.save(any(TypeAssurance.class))).thenAnswer(i -> i.getArgument(0));
    }

    @AfterEach
    void liberer() {
        JpaUtil.unbind();
    }

    private static TypeAssuranceDemande demande(String code, Set<Long> garanties) {
        return new TypeAssuranceDemande(code, " Assurance animaux ", "Chiens et chats",
                new BigDecimal("120.00"), garanties);
    }

    @Test
    void unTypeEstCreeActifAvecSesGaranties() {
        when(typeDao.findByCode("ANIMAUX")).thenReturn(Optional.empty());

        TypeAssurance cree = service.creer(demande("ANIMAUX", Set.of(1L, 2L)));

        assertEquals("ANIMAUX", cree.getCode());
        assertEquals("Assurance animaux", cree.getNom());
        assertEquals(new BigDecimal("120.00"), cree.getPrixBase());
        assertTrue(cree.isActif());
        assertEquals(Set.of(rc, assistance), cree.getGarantiesDisponibles());
        verify(tx).commit();
    }

    @Test
    void unCodeEnDoubleEstRefuse() {
        when(typeDao.findByCode("AUTO")).thenReturn(Optional.of(auto));
        when(tx.isActive()).thenReturn(false, true);

        RegleMetierException e = assertThrows(RegleMetierException.class,
                () -> service.creer(demande("AUTO", Set.of(1L))));

        assertEquals("Ce code existe déjà.", e.getMessage());
        verify(typeDao, never()).save(any());
        verify(tx).rollback();
    }

    @Test
    void uneGarantieDesactiveeOuInconnueEstRefusee() {
        when(typeDao.findByCode("ANIMAUX")).thenReturn(Optional.empty());

        assertThrows(RegleMetierException.class, () -> service.creer(demande("ANIMAUX", Set.of(1L, 3L))));
        assertThrows(RegleMetierException.class, () -> service.creer(demande("ANIMAUX", Set.of(99L))));
        verify(typeDao, never()).save(any());
    }

    @Test
    void modifierRemplaceLesGarantiesSansChangerLeCode() {
        TypeAssurance modifie = service.modifier(10L, demande("AUTRE", Set.of(1L)));

        assertEquals("AUTO", modifie.getCode());
        assertEquals("Assurance animaux", modifie.getNom());
        assertEquals(Set.of(rc), modifie.getGarantiesDisponibles());
    }

    @Test
    void desactiverPuisReactiver() {
        assertFalse(service.desactiver(10L).isActif());
        assertTrue(service.reactiver(10L).isActif());
    }

    @Test
    void unTypeInconnuEstRefuse() {
        assertThrows(RegleMetierException.class, () -> service.desactiver(99L));
        assertThrows(RegleMetierException.class, () -> service.reactiver(99L));
        assertThrows(RegleMetierException.class, () -> service.modifier(99L, demande("AUTO", Set.of(1L))));
    }

    @Test
    void laListeIndiqueLeNombreDeContrats() {
        TypeAssurance sante = new TypeAssurance();
        sante.setId(11L);
        when(typeDao.findAllAvecGaranties()).thenReturn(List.of(auto, sante));
        when(typeDao.compterContrats()).thenReturn(Map.of(10L, 4L));

        List<TypeAssuranceLigne> lignes = service.lister();

        assertEquals(4L, lignes.get(0).nombreContrats());
        assertEquals(3, lignes.get(0).getNombreGaranties());
        assertEquals(0L, lignes.get(1).nombreContrats());
    }
}
