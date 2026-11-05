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

import com.assurflow.model.CommentaireSinistre;
import com.assurflow.model.HistoriqueStatutSinistre;
import com.assurflow.model.PieceRequise;
import com.assurflow.model.Sinistre;
import com.assurflow.model.TypeSinistre;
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

class SinistresDaoTest {

    private final EntityManager em = mock(EntityManager.class);
    private final SinistreDao sinistres = new SinistreDao();
    private final PieceRequiseDao piecesRequises = new PieceRequiseDao();
    private final CommentaireSinistreDao commentaires = new CommentaireSinistreDao();
    private final HistoriqueStatutSinistreDao historiques = new HistoriqueStatutSinistreDao();

    @BeforeEach
    void lier() {
        JpaUtil.bind(em);
    }

    @AfterEach
    void delier() {
        JpaUtil.unbind();
    }

    @Test
    void numeroDeSinistreAuBonFormat() {
        assertEquals("SIN-2026-000001", SinistreDao.formater(2026, 1));
        assertEquals("SIN-2026-000045", SinistreDao.formater(2026, 45));
        assertTrue(SinistreDao.formater(2026, 999_999).length() <= 20);
    }

    @Test
    void nextNumeroUtiliseSaSequenceEtLAnneeEnCours() {
        Query requete = mock(Query.class, RETURNS_SELF);
        when(em.createNativeQuery("SELECT nextval(:seq)")).thenReturn(requete);
        when(requete.getSingleResult()).thenReturn(12L);

        assertEquals("SIN-" + Year.now().getValue() + "-000012", sinistres.nextNumero());
        verify(requete).setParameter("seq", "seq_numero_sinistre");
    }

    @Test
    @SuppressWarnings("unchecked")
    void findByClientPasseParLeContratEtTrieDuPlusRecentAuPlusAncien() {
        TypedQuery<Sinistre> requete = mock(TypedQuery.class, RETURNS_SELF);
        when(em.createQuery(anyString(), eq(Sinistre.class))).thenReturn(requete);
        when(requete.getResultList()).thenReturn(List.of());

        sinistres.findByClient(5L);

        verify(em).createQuery("SELECT s FROM Sinistre s WHERE s.contrat.client.id = :clientId"
                + " ORDER BY s.dateDeclaration DESC, s.id DESC", Sinistre.class);
        verify(requete).setParameter("clientId", 5L);
    }

    @Test
    @SuppressWarnings("unchecked")
    void findByNumeroChercheParNumero() {
        TypedQuery<Sinistre> requete = mock(TypedQuery.class, RETURNS_SELF);
        when(em.createQuery(anyString(), eq(Sinistre.class))).thenReturn(requete);
        when(requete.getResultStream()).thenReturn(Stream.empty());

        assertTrue(sinistres.findByNumero("SIN-2026-000001").isEmpty());
        verify(em).createQuery("SELECT s FROM Sinistre s WHERE s.numero = :numero", Sinistre.class);
        verify(requete).setParameter("numero", "SIN-2026-000001");
    }

    @Test
    @SuppressWarnings("unchecked")
    void findDetailChargeContratGarantieEtPiecesSansExclureLesSinistresSansPiece() {
        TypedQuery<Sinistre> requete = mock(TypedQuery.class, RETURNS_SELF);
        when(em.createQuery(anyString(), eq(Sinistre.class))).thenReturn(requete);
        when(requete.getResultStream()).thenReturn(Stream.empty());

        assertTrue(sinistres.findDetail(3L).isEmpty());
        verify(em).createQuery("SELECT DISTINCT s FROM Sinistre s"
                + " JOIN FETCH s.contrat"
                + " JOIN FETCH s.garantie"
                + " LEFT JOIN FETCH s.pieces"
                + " WHERE s.id = :id", Sinistre.class);
        verify(requete).setParameter("id", 3L);
    }

    @Test
    void lesRecherchesSansCleNInterrogentPasLaBase() {
        assertTrue(sinistres.findDetail(null).isEmpty());
        assertTrue(sinistres.findByNumero(null).isEmpty());
        verify(em, never()).createQuery(anyString(), eq(Sinistre.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void findByTypeNeRenvoieQueLesPiecesDuTypeDemande() {
        TypedQuery<PieceRequise> requete = mock(TypedQuery.class, RETURNS_SELF);
        when(em.createQuery(anyString(), eq(PieceRequise.class))).thenReturn(requete);
        when(requete.getResultList()).thenReturn(List.of());

        piecesRequises.findByType(TypeSinistre.VOL);

        verify(em).createQuery("SELECT p FROM PieceRequise p WHERE p.typeSinistre = :type ORDER BY p.id",
                PieceRequise.class);
        verify(requete).setParameter("type", TypeSinistre.VOL);
    }

    @Test
    @SuppressWarnings("unchecked")
    void lesCommentairesSontFiltresSeulementSiLeClientLesLit() {
        TypedQuery<CommentaireSinistre> requete = mock(TypedQuery.class, RETURNS_SELF);
        when(em.createQuery(anyString(), eq(CommentaireSinistre.class))).thenReturn(requete);
        when(requete.getResultList()).thenReturn(List.of());

        commentaires.findBySinistre(8L, false);
        commentaires.findBySinistre(8L, true);

        verify(em).createQuery("SELECT c FROM CommentaireSinistre c WHERE c.sinistre.id = :id"
                + " ORDER BY c.dateCreation, c.id", CommentaireSinistre.class);
        verify(em).createQuery("SELECT c FROM CommentaireSinistre c WHERE c.sinistre.id = :id"
                + " AND c.visibleClient = true ORDER BY c.dateCreation, c.id", CommentaireSinistre.class);
    }

    @Test
    @SuppressWarnings("unchecked")
    void lHistoriqueEstEnOrdreChronologique() {
        TypedQuery<HistoriqueStatutSinistre> requete = mock(TypedQuery.class, RETURNS_SELF);
        when(em.createQuery(anyString(), eq(HistoriqueStatutSinistre.class))).thenReturn(requete);
        when(requete.getResultList()).thenReturn(List.of());

        historiques.findBySinistre(8L);

        verify(em).createQuery("SELECT h FROM HistoriqueStatutSinistre h WHERE h.sinistre.id = :id"
                + " ORDER BY h.dateChangement, h.id", HistoriqueStatutSinistre.class);
        verify(requete).setParameter("id", 8L);
    }
}
