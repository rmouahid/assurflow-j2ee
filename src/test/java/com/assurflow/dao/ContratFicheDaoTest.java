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

import com.assurflow.model.Contrat;
import com.assurflow.model.Sinistre;
import com.assurflow.util.JpaUtil;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Requêtes de la fiche contrat de l'agent. */
class ContratFicheDaoTest {

    private final EntityManager em = mock(EntityManager.class);
    private final ContratDao contrats = new ContratDao();
    private final SinistreDao sinistres = new SinistreDao();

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
    void findFicheChargeAussiLAgentEtLeContratDOrigine() {
        TypedQuery<Contrat> requete = mock(TypedQuery.class, RETURNS_SELF);
        when(em.createQuery(anyString(), eq(Contrat.class))).thenReturn(requete);
        Contrat contrat = new Contrat();
        when(requete.getResultStream()).thenReturn(Stream.of(contrat));

        assertEquals(Optional.of(contrat), contrats.findFiche(3L));
        verify(em).createQuery("SELECT DISTINCT c FROM Contrat c"
                + " JOIN FETCH c.client cl"
                + " JOIN FETCH cl.utilisateur"
                + " JOIN FETCH c.typeAssurance"
                + " LEFT JOIN FETCH c.garanties"
                + " LEFT JOIN FETCH c.agent"
                + " LEFT JOIN FETCH c.contratOrigine"
                + " WHERE c.id = :id", Contrat.class);
        verify(requete).setParameter("id", 3L);
    }

    @Test
    @SuppressWarnings("unchecked")
    void unContratInexistantDonneUneFicheVide() {
        TypedQuery<Contrat> requete = mock(TypedQuery.class, RETURNS_SELF);
        when(em.createQuery(anyString(), eq(Contrat.class))).thenReturn(requete);
        when(requete.getResultStream()).thenReturn(Stream.empty());

        assertTrue(contrats.findFiche(404L).isEmpty());
    }

    @Test
    void sansIdentifiantAucuneRequete() {
        assertTrue(contrats.findFiche(null).isEmpty());
        assertTrue(contrats.findRenouvellement(null).isEmpty());
        verify(em, never()).createQuery(anyString(), eq(Contrat.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void findRenouvellementChercheLeContratQuiADeCeContratSonOrigine() {
        TypedQuery<Contrat> requete = mock(TypedQuery.class, RETURNS_SELF);
        when(em.createQuery(anyString(), eq(Contrat.class))).thenReturn(requete);
        when(requete.getResultStream()).thenReturn(Stream.empty());

        assertTrue(contrats.findRenouvellement(3L).isEmpty());
        verify(em).createQuery("SELECT c FROM Contrat c WHERE c.contratOrigine.id = :origineId", Contrat.class);
        verify(requete).setParameter("origineId", 3L);
    }

    @Test
    @SuppressWarnings("unchecked")
    void lesSinistresDUnContratSontDuPlusRecentAuPlusAncienAvecLeurGarantie() {
        TypedQuery<Sinistre> requete = mock(TypedQuery.class, RETURNS_SELF);
        when(em.createQuery(anyString(), eq(Sinistre.class))).thenReturn(requete);
        when(requete.getResultList()).thenReturn(List.of());

        sinistres.findByContrat(3L);

        verify(em).createQuery("SELECT s FROM Sinistre s JOIN FETCH s.garantie WHERE s.contrat.id = :contratId"
                + " ORDER BY s.dateDeclaration DESC, s.id DESC", Sinistre.class);
        verify(requete).setParameter("contratId", 3L);
    }

    @Test
    @SuppressWarnings("unchecked")
    void findEchusChercheLesActifsEtSuspendusDontLaFinEstPassee() {
        TypedQuery<Contrat> requete = mock(TypedQuery.class, RETURNS_SELF);
        when(em.createQuery(anyString(), eq(Contrat.class))).thenReturn(requete);
        when(requete.getResultList()).thenReturn(List.of());
        java.time.LocalDate aujourdhui = java.time.LocalDate.of(2026, 11, 22);

        contrats.findEchus(aujourdhui);

        verify(em).createQuery(
                "SELECT c FROM Contrat c WHERE c.statut IN :statuts AND c.dateFin < :aujourdhui", Contrat.class);
        verify(requete).setParameter("statuts", List.of(
                com.assurflow.model.StatutContrat.ACTIF, com.assurflow.model.StatutContrat.SUSPENDU));
        verify(requete).setParameter("aujourdhui", aujourdhui);
    }
}
