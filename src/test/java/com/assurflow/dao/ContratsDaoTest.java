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

import com.assurflow.model.Contrat;
import com.assurflow.model.Paiement;
import com.assurflow.util.JpaUtil;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.TypedQuery;
import java.time.Year;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ContratsDaoTest {

    private final EntityManager em = mock(EntityManager.class);
    private final ContratDao contrats = new ContratDao();
    private final PaiementDao paiements = new PaiementDao();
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
    void numerosDeContratEtDePaiementAuBonFormat() {
        assertEquals("CTR-2026-000001", ContratDao.formater(2026, 1));
        assertEquals("PAY-2026-000042", PaiementDao.formater(2026, 42));
        assertTrue(ContratDao.formater(2026, 999_999).length() <= 20);
    }

    @Test
    void nextNumeroEtNextReferenceUtilisentLeursSequencesEtLAnneeEnCours() {
        Query requete = mock(Query.class, RETURNS_SELF);
        when(em.createNativeQuery("SELECT nextval(:seq)")).thenReturn(requete);
        when(requete.getSingleResult()).thenReturn(1L, 7L);
        int annee = Year.now().getValue();

        assertEquals("CTR-" + annee + "-000001", contrats.nextNumero());
        assertEquals("PAY-" + annee + "-000007", paiements.nextReference());
        verify(requete).setParameter("seq", "seq_numero_contrat");
        verify(requete).setParameter("seq", "seq_reference_paiement");
    }

    @Test
    @SuppressWarnings("unchecked")
    void findByClientTrieDuPlusRecentAuPlusAncien() {
        TypedQuery<Contrat> requete = mock(TypedQuery.class, RETURNS_SELF);
        when(em.createQuery(anyString(), eq(Contrat.class))).thenReturn(requete);
        when(requete.getResultList()).thenReturn(List.of());

        contrats.findByClient(5L);

        verify(em).createQuery("SELECT c FROM Contrat c WHERE c.client.id = :clientId"
                + " ORDER BY c.dateCreation DESC, c.id DESC", Contrat.class);
        verify(requete).setParameter("clientId", 5L);
    }

    @Test
    @SuppressWarnings("unchecked")
    void findDetailChargeClientUtilisateurTypeEtGaranties() {
        TypedQuery<Contrat> requete = mock(TypedQuery.class, RETURNS_SELF);
        when(em.createQuery(anyString(), eq(Contrat.class))).thenReturn(requete);
        when(requete.getResultStream()).thenReturn(Stream.empty());

        assertTrue(contrats.findDetail(3L).isEmpty());
        verify(em).createQuery("SELECT DISTINCT c FROM Contrat c"
                + " JOIN FETCH c.client cl"
                + " JOIN FETCH cl.utilisateur"
                + " JOIN FETCH c.typeAssurance"
                + " LEFT JOIN FETCH c.garanties"
                + " WHERE c.id = :id", Contrat.class);
    }

    @Test
    void lesRecherchesSansCleNInterrogentPasLaBase() {
        assertTrue(contrats.findDetail(null).isEmpty());
        assertTrue(contrats.findByNumero(null).isEmpty());
        assertFalse(garanties.isUtilisee(null));
        verify(em, never()).createQuery(anyString(), eq(Contrat.class));
        verify(em, never()).createQuery(anyString(), eq(Long.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void lesPaiementsSontTriesParEcheance() {
        TypedQuery<Paiement> requete = mock(TypedQuery.class, RETURNS_SELF);
        when(em.createQuery(anyString(), eq(Paiement.class))).thenReturn(requete);
        when(requete.getResultList()).thenReturn(List.of());

        paiements.findByContrat(2L);
        paiements.findByClient(9L);

        verify(em).createQuery("SELECT p FROM Paiement p WHERE p.contrat.id = :contratId"
                + " ORDER BY p.dateEcheance, p.id", Paiement.class);
        verify(em).createQuery("SELECT p FROM Paiement p JOIN FETCH p.contrat c WHERE c.client.id = :clientId"
                + " ORDER BY p.dateEcheance, p.id", Paiement.class);
        verify(requete).setParameter("contratId", 2L);
        verify(requete).setParameter("clientId", 9L);
    }

    @Test
    @SuppressWarnings("unchecked")
    void isUtiliseeCompteLesContratsQuiPortentLaGarantie() {
        TypedQuery<Long> requete = mock(TypedQuery.class, RETURNS_SELF);
        when(em.createQuery(anyString(), eq(Long.class))).thenReturn(requete);
        when(requete.getSingleResult()).thenReturn(2L, 0L);

        assertTrue(garanties.isUtilisee(4L));
        assertFalse(garanties.isUtilisee(4L));
    }
}
