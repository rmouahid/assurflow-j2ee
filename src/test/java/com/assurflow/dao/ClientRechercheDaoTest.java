package com.assurflow.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.assurflow.model.Client;
import com.assurflow.util.JpaUtil;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Recherche des clients : {@code ClientDao.rechercher}, {@code compter} et {@code findFiche}. */
class ClientRechercheDaoTest {

    private static final String WHERE = " WHERE (LOWER(c.numeroClient) LIKE :texte"
            + " OR LOWER(u.nom) LIKE :texte"
            + " OR LOWER(u.prenom) LIKE :texte"
            + " OR LOWER(u.email) LIKE :texte"
            + " OR LOWER(c.ville) LIKE :texte)";

    private final EntityManager em = mock(EntityManager.class);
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
    void sansTexteAucuneCondition() {
        assertEquals("", ClientDao.clause(null));
        assertEquals("", ClientDao.clause("  "));
    }

    @Test
    void leTexteChercheDansNumeroNomPrenomEmailEtVille() {
        assertEquals(WHERE, ClientDao.clause("dupont"));
        assertFalse(ClientDao.clause("' OR 1=1 --").contains("1=1"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void rechercherEstInsensibleALaCasseTrieParNomEtPagine() {
        TypedQuery<Client> requete = mock(TypedQuery.class, RETURNS_SELF);
        when(em.createQuery(anyString(), eq(Client.class))).thenReturn(requete);
        when(requete.getResultList()).thenReturn(List.of());

        clients.rechercher("  DuPont ", 2, 20);

        verify(em).createQuery("SELECT c FROM Client c JOIN FETCH c.utilisateur u" + WHERE
                + " ORDER BY LOWER(u.nom), LOWER(u.prenom), c.id", Client.class);
        verify(requete).setParameter("texte", "%dupont%");
        verify(requete).setFirstResult(40);
        verify(requete).setMaxResults(20);
    }

    @Test
    @SuppressWarnings("unchecked")
    void rechercherParNumeroClient() {
        TypedQuery<Client> requete = mock(TypedQuery.class, RETURNS_SELF);
        when(em.createQuery(anyString(), eq(Client.class))).thenReturn(requete);
        when(requete.getResultList()).thenReturn(List.of());

        clients.rechercher("CLI-000001", 0, 20);

        verify(requete).setParameter("texte", "%cli-000001%");
    }

    @Test
    @SuppressWarnings("unchecked")
    void sansTexteLeParametreNEstPasPose() {
        TypedQuery<Client> requete = mock(TypedQuery.class, RETURNS_SELF);
        when(em.createQuery(anyString(), eq(Client.class))).thenReturn(requete);
        when(requete.getResultList()).thenReturn(List.of());

        clients.rechercher(null, 0, 20);

        verify(em).createQuery("SELECT c FROM Client c JOIN FETCH c.utilisateur u"
                + " ORDER BY LOWER(u.nom), LOWER(u.prenom), c.id", Client.class);
        verify(requete, never()).setParameter(eq("texte"), anyString());
    }

    @Test
    @SuppressWarnings("unchecked")
    void compterUtiliseLeMemeFiltre() {
        TypedQuery<Long> requete = mock(TypedQuery.class, RETURNS_SELF);
        when(em.createQuery(anyString(), eq(Long.class))).thenReturn(requete);
        when(requete.getSingleResult()).thenReturn(7L);

        assertEquals(7L, clients.compter("Paris"));
        verify(em).createQuery("SELECT COUNT(c) FROM Client c JOIN c.utilisateur u" + WHERE, Long.class);
        verify(requete).setParameter("texte", "%paris%");
    }

    @Test
    @SuppressWarnings("unchecked")
    void findFicheChargeLUtilisateur() {
        TypedQuery<Client> requete = mock(TypedQuery.class, RETURNS_SELF);
        when(em.createQuery(anyString(), eq(Client.class))).thenReturn(requete);
        Client client = new Client();
        when(requete.getResultStream()).thenReturn(Stream.of(client));

        assertEquals(Optional.of(client), clients.findFiche(4L));
        verify(requete).setParameter("id", 4L);
    }

    @Test
    void findFicheSansIdentifiantNInterrogePasLaBase() {
        assertTrue(clients.findFiche(null).isEmpty());
        verify(em, never()).createQuery(anyString(), eq(Client.class));
    }
}
