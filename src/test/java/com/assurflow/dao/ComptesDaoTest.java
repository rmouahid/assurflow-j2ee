package com.assurflow.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.assurflow.model.Client;
import com.assurflow.model.Role;
import com.assurflow.model.Utilisateur;
import com.assurflow.util.JpaUtil;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.TypedQuery;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ComptesDaoTest {

    private final EntityManager em = mock(EntityManager.class);
    private final UtilisateurDao utilisateurs = new UtilisateurDao();
    private final ClientDao clients = new ClientDao();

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
    void findByEmailCompareEnMinuscules() {
        TypedQuery<Utilisateur> requete = mock(TypedQuery.class, RETURNS_SELF);
        when(em.createQuery(anyString(), eq(Utilisateur.class))).thenReturn(requete);
        Utilisateur trouve = new Utilisateur();
        when(requete.getResultStream()).thenReturn(Stream.of(trouve));

        assertEquals(trouve, utilisateurs.findByEmail("  Jean.Dupont@Mail.FR ").orElseThrow());
        verify(em).createQuery("SELECT u FROM Utilisateur u WHERE LOWER(u.email) = :email", Utilisateur.class);
        verify(requete).setParameter("email", "jean.dupont@mail.fr");
    }

    @Test
    void findByEmailNullNInterrogePasLaBase() {
        assertTrue(utilisateurs.findByEmail(null).isEmpty());
        assertFalse(utilisateurs.existsByEmail(null));
        verify(em, never()).createQuery(anyString(), eq(Utilisateur.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void existsByEmailCompteLesUtilisateurs() {
        TypedQuery<Long> requete = mock(TypedQuery.class, RETURNS_SELF);
        when(em.createQuery(anyString(), eq(Long.class))).thenReturn(requete);
        when(requete.getSingleResult()).thenReturn(1L, 0L);

        assertTrue(utilisateurs.existsByEmail("A@B.fr"));
        assertFalse(utilisateurs.existsByEmail("A@B.fr"));
        verify(requete, times(2)).setParameter("email", "a@b.fr");
    }

    @Test
    @SuppressWarnings("unchecked")
    void findByRoleFiltreSurLeRole() {
        TypedQuery<Utilisateur> requete = mock(TypedQuery.class, RETURNS_SELF);
        when(em.createQuery(anyString(), eq(Utilisateur.class))).thenReturn(requete);
        when(requete.getResultList()).thenReturn(List.of());

        utilisateurs.findByRole(Role.AGENT);

        verify(requete).setParameter("role", Role.AGENT);
    }

    @Test
    @SuppressWarnings("unchecked")
    void findByUtilisateurIdEtFindByNumero() {
        TypedQuery<Client> requete = mock(TypedQuery.class, RETURNS_SELF);
        when(em.createQuery(anyString(), eq(Client.class))).thenReturn(requete);
        when(requete.getResultStream()).thenReturn(Stream.empty(), Stream.empty());

        assertTrue(clients.findByUtilisateurId(3L).isEmpty());
        assertTrue(clients.findByNumero("CLI-000001").isEmpty());
        verify(requete).setParameter("id", 3L);
        verify(requete).setParameter("numero", "CLI-000001");
        assertTrue(clients.findByUtilisateurId(null).isEmpty());
    }

    @Test
    void nextNumeroFormateSurSixChiffres() {
        Query requete = mock(Query.class, RETURNS_SELF);
        when(em.createNativeQuery("SELECT nextval(:seq)")).thenReturn(requete);
        when(requete.getSingleResult()).thenReturn(1L, 2L);

        assertEquals("CLI-000001", clients.nextNumero());
        assertEquals("CLI-000002", clients.nextNumero());
        verify(requete, times(2)).setParameter("seq", "seq_numero_client");
    }

    @Test
    void formaterTientDansLaColonne() {
        assertEquals("CLI-999999", ClientDao.formater(999_999));
        assertEquals(10, ClientDao.formater(1).length());
    }
}
