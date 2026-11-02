package com.assurflow.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityTransaction;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

class TxTest {

    private final EntityManager em = mock(EntityManager.class);
    private final EntityTransaction tx = mock(EntityTransaction.class);

    @BeforeEach
    void lier() {
        when(em.getTransaction()).thenReturn(tx);
        JpaUtil.bind(em);
    }

    @AfterEach
    void delier() {
        JpaUtil.unbind();
    }

    @Test
    void commitEnCasDeSucces() {
        String resultat = Tx.call(e -> "ok");

        assertEquals("ok", resultat);
        InOrder ordre = inOrder(tx);
        ordre.verify(tx).begin();
        ordre.verify(tx).commit();
        verify(tx, never()).rollback();
    }

    @Test
    void rollbackEtRelanceEnCasDException() {
        when(tx.isActive()).thenReturn(false, true);
        IllegalArgumentException erreur = new IllegalArgumentException("refusé");

        RuntimeException levee = assertThrows(RuntimeException.class, () -> Tx.run(e -> {
            throw erreur;
        }));

        assertSame(erreur, levee);
        verify(tx).rollback();
        verify(tx, never()).commit();
    }

    @Test
    void participeALaTransactionEnglobante() {
        when(tx.isActive()).thenReturn(true);

        Tx.run(e -> {
        });

        verify(tx, never()).begin();
        verify(tx, never()).commit();
        verify(tx, never()).rollback();
    }

    @Test
    void leTravailRecoitLEntityManagerDeLaRequete() {
        assertSame(em, Tx.call(e -> e));
    }

    @Test
    void horsRequeteAucunEntityManager() {
        JpaUtil.unbind();
        IllegalStateException e = assertThrows(IllegalStateException.class, JpaUtil::em);
        assertEquals("Aucun EntityManager lié à la requête", e.getMessage());
    }
}
