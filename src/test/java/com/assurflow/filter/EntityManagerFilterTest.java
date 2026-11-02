package com.assurflow.filter;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.assurflow.util.JpaUtil;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityTransaction;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import org.junit.jupiter.api.Test;

class EntityManagerFilterTest {

    private final EntityManager em = mock(EntityManager.class);
    private final EntityTransaction tx = mock(EntityTransaction.class);
    private final FilterChain chain = mock(FilterChain.class);
    private final EntityManagerFilter filtre = new EntityManagerFilter(() -> em);

    EntityManagerFilterTest() {
        when(em.getTransaction()).thenReturn(tx);
    }

    @Test
    void lieLEntityManagerPendantLaRequetePuisLeFerme() throws Exception {
        doAnswer(i -> {
            assertSame(em, JpaUtil.em());
            return null;
        }).when(chain).doFilter(any(), any());

        filtre.doFilter(mock(ServletRequest.class), mock(ServletResponse.class), chain);

        verify(em).close();
        verify(tx, never()).rollback();
        assertThrows(IllegalStateException.class, JpaUtil::em);
    }

    @Test
    void annuleLaTransactionResteeOuverteEtFermeMemeSurException() throws Exception {
        when(tx.isActive()).thenReturn(true);
        doThrow(new ServletException("panne")).when(chain).doFilter(any(), any());

        assertThrows(ServletException.class,
                () -> filtre.doFilter(mock(ServletRequest.class), mock(ServletResponse.class), chain));

        verify(tx).rollback();
        verify(em).close();
        assertThrows(IllegalStateException.class, JpaUtil::em);
    }
}
