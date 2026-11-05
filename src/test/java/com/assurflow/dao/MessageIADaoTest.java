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

import com.assurflow.model.MessageIA;
import com.assurflow.model.RoleMessage;
import com.assurflow.util.JpaUtil;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MessageIADaoTest {

    private final EntityManager em = mock(EntityManager.class);
    private final MessageIADao messages = new MessageIADao();

    @BeforeEach
    void lier() {
        JpaUtil.bind(em);
    }

    @AfterEach
    void delier() {
        JpaUtil.unbind();
    }

    private static MessageIA message(String contenu) {
        MessageIA m = new MessageIA();
        m.setContenu(contenu);
        return m;
    }

    @Test
    @SuppressWarnings("unchecked")
    void findDerniersRenvoieLesPlusRecentsDansLOrdreChronologique() {
        TypedQuery<MessageIA> requete = mock(TypedQuery.class, RETURNS_SELF);
        when(em.createQuery(anyString(), eq(MessageIA.class))).thenReturn(requete);
        // La base renvoie du plus récent au plus ancien…
        when(requete.getResultList()).thenReturn(List.of(message("3"), message("2"), message("1")));

        List<MessageIA> derniers = messages.findDerniers(7L, 3);

        // … le DAO les remet dans l'ordre de la conversation.
        assertEquals(List.of("1", "2", "3"), derniers.stream().map(MessageIA::getContenu).toList());
        verify(em).createQuery("SELECT m FROM MessageIA m WHERE m.client.id = :clientId"
                + " ORDER BY m.dateCreation DESC, m.id DESC", MessageIA.class);
        verify(requete).setMaxResults(3);
    }

    @Test
    void findDerniersAvecNNulNInterrogePasLaBase() {
        assertTrue(messages.findDerniers(7L, 0).isEmpty());
        verify(em, never()).createQuery(anyString(), eq(MessageIA.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void countDepuisNeCompteQueLesQuestionsDuClient() {
        TypedQuery<Long> requete = mock(TypedQuery.class, RETURNS_SELF);
        when(em.createQuery(anyString(), eq(Long.class))).thenReturn(requete);
        when(requete.getSingleResult()).thenReturn(4L);
        LocalDateTime depuis = LocalDateTime.of(2026, 11, 5, 9, 0);

        assertEquals(4L, messages.countDepuis(7L, depuis));
        verify(requete).setParameter("role", RoleMessage.UTILISATEUR);
        verify(requete).setParameter("depuis", depuis);
    }
}
