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
import com.assurflow.model.Garantie;
import com.assurflow.service.dto.GarantieDemande;
import com.assurflow.util.JpaUtil;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityTransaction;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GarantieServiceTest {

    private final GarantieDao garantieDao = mock(GarantieDao.class);
    private final EntityTransaction tx = mock(EntityTransaction.class);
    private final GarantieService service = new GarantieService(garantieDao);

    private final Garantie vol = new Garantie();

    @BeforeEach
    void preparer() {
        EntityManager em = mock(EntityManager.class);
        when(em.getTransaction()).thenReturn(tx);
        JpaUtil.bind(em);

        vol.setId(10L);
        vol.setCode("VOL");
        vol.setNom("Vol");
        when(garantieDao.findById(10L)).thenReturn(Optional.of(vol));
        when(garantieDao.save(any(Garantie.class))).thenAnswer(i -> i.getArgument(0));
    }

    @AfterEach
    void liberer() {
        JpaUtil.unbind();
    }

    private static GarantieDemande demande(String code) {
        return new GarantieDemande(code, " Bris de glace ", "Pare-brise et vitres", new BigDecimal("1000.00"),
                new BigDecimal("50.00"), new BigDecimal("30.00"));
    }

    @Test
    void uneGarantieInutiliseeEstSupprimee() {
        when(garantieDao.isUtilisee(10L)).thenReturn(false);

        assertEquals(GarantieService.Action.SUPPRIMEE, service.supprimerOuDesactiver(10L));

        verify(garantieDao).retirerDesTypes(10L);
        verify(garantieDao).delete(vol);
        assertTrue(vol.isActif());
        verify(tx).commit();
    }

    @Test
    void uneGarantieUtiliseeEstDesactiveeEtPasSupprimee() {
        when(garantieDao.isUtilisee(10L)).thenReturn(true);

        assertEquals(GarantieService.Action.DESACTIVEE, service.supprimerOuDesactiver(10L));

        assertFalse(vol.isActif());
        verify(garantieDao).save(vol);
        verify(garantieDao, never()).delete(any());
        verify(garantieDao, never()).retirerDesTypes(any());
    }

    @Test
    void unCodeEnDoubleEstRefuse() {
        when(garantieDao.findByCode("VOL")).thenReturn(Optional.of(vol));
        when(tx.isActive()).thenReturn(false, true);

        RegleMetierException e = assertThrows(RegleMetierException.class, () -> service.creer(demande("VOL")));

        assertEquals("Ce code existe déjà.", e.getMessage());
        verify(garantieDao, never()).save(any());
        verify(tx).rollback();
    }

    @Test
    void uneGarantieEstCreeeActive() {
        when(garantieDao.findByCode("BRIS_DE_GLACE")).thenReturn(Optional.empty());

        Garantie creee = service.creer(demande("BRIS_DE_GLACE"));

        assertEquals("BRIS_DE_GLACE", creee.getCode());
        assertEquals("Bris de glace", creee.getNom());
        assertTrue(creee.isActif());
        assertEquals(new BigDecimal("30.00"), creee.getTarifAnnuel());
    }

    @Test
    void leCodeNEstJamaisModifie() {
        Garantie modifiee = service.modifier(10L, demande("AUTRE"));

        assertEquals("VOL", modifiee.getCode());
        assertEquals("Bris de glace", modifiee.getNom());
        assertEquals(new BigDecimal("1000.00"), modifiee.getPlafond());
    }

    @Test
    void reactiverRendLaGarantieActive() {
        vol.setActif(false);

        assertTrue(service.reactiver(10L).isActif());
    }

    @Test
    void uneGarantieInconnueEstRefusee() {
        assertThrows(RegleMetierException.class, () -> service.supprimerOuDesactiver(99L));
        assertThrows(RegleMetierException.class, () -> service.reactiver(99L));
        assertThrows(RegleMetierException.class, () -> service.modifier(99L, demande("VOL")));
    }
}
