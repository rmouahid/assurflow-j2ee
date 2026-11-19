package com.assurflow.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.assurflow.model.Sinistre;
import com.assurflow.model.StatutSinistre;
import com.assurflow.model.TypeSinistre;
import com.assurflow.util.JpaUtil;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Recherche des sinistres côté agent : {@code SinistreDao.rechercher} et {@code compter}. */
class SinistreRechercheDaoTest {

    private static final String WHERE_TEXTE = " WHERE (LOWER(s.numero) LIKE :texte OR LOWER(c.numero) LIKE :texte"
            + " OR LOWER(CONCAT(u.prenom, ' ', u.nom)) LIKE :texte"
            + " OR LOWER(CONCAT(u.nom, ' ', u.prenom)) LIKE :texte)";

    private final EntityManager em = mock(EntityManager.class);
    private final SinistreDao sinistres = new SinistreDao();
    private final Map<String, Object> params = new HashMap<>();

    @BeforeEach
    void lier() {
        JpaUtil.bind(em);
    }

    @AfterEach
    void delier() {
        JpaUtil.unbind();
    }

    @Test
    void sansFiltreIlNYAPasDeWhere() {
        assertEquals("", SinistreDao.where(null, null, null, null, 7L, params));
        assertEquals("", SinistreDao.where(" ", null, null, false, 7L, params));
        assertTrue(params.isEmpty());
    }

    @Test
    void leTexteChercheDansLesNumerosEtLeNomDuClientSansCasse() {
        assertEquals(WHERE_TEXTE, SinistreDao.where(" SIN-2026 ", null, null, null, null, params));
        assertEquals(Map.of("texte", "%sin-2026%"), params);
    }

    @Test
    void filtreParStatutEtParType() {
        String where = SinistreDao.where(null, StatutSinistre.DECLARE, TypeSinistre.VOL, null, null, params);

        assertEquals(" WHERE s.statut = :statut AND s.typeSinistre = :type", where);
        assertEquals(Map.of("statut", StatutSinistre.DECLARE, "type", TypeSinistre.VOL), params);
    }

    @Test
    void mesDossiersNeGardeQueLesSinistresDontJeSuisLAgentTraitant() {
        assertEquals(" WHERE s.agentTraitant.id = :agentId", SinistreDao.where(null, null, null, true, 7L, params));
        assertEquals(Map.of("agentId", 7L), params);
    }

    @Test
    void leTexteSaisiNEstJamaisDansLaRequete() {
        String where = SinistreDao.where("' OR 1=1 --", null, null, null, null, params);

        assertFalse(where.contains("1=1"));
        assertEquals("%' or 1=1 --%", params.get("texte"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void rechercherMetLesDeclaresDAbordEtPagine() {
        TypedQuery<Sinistre> requete = mock(TypedQuery.class, RETURNS_SELF);
        when(em.createQuery(anyString(), eq(Sinistre.class))).thenReturn(requete);
        when(requete.getResultList()).thenReturn(List.of());

        sinistres.rechercher(null, null, null, true, 7L, 2, 20);

        verify(em).createQuery("SELECT s FROM Sinistre s"
                + " JOIN FETCH s.contrat c"
                + " JOIN FETCH c.client cl"
                + " JOIN FETCH cl.utilisateur u"
                + " LEFT JOIN FETCH s.agentTraitant a"
                + " WHERE s.agentTraitant.id = :agentId"
                + " ORDER BY CASE WHEN s.statut = com.assurflow.model.StatutSinistre.DECLARE THEN 0 ELSE 1 END,"
                + " s.dateDeclaration DESC, s.id DESC", Sinistre.class);
        verify(requete).setParameter("agentId", 7L);
        verify(requete).setFirstResult(40);
        verify(requete).setMaxResults(20);
    }

    @Test
    @SuppressWarnings("unchecked")
    void compterUtiliseLesMemesFiltres() {
        TypedQuery<Long> requete = mock(TypedQuery.class, RETURNS_SELF);
        when(em.createQuery(anyString(), eq(Long.class))).thenReturn(requete);
        when(requete.getSingleResult()).thenReturn(3L);

        assertEquals(3L, sinistres.compter(null, StatutSinistre.EN_ANALYSE, null, null, 7L));
        verify(em).createQuery("SELECT COUNT(s) FROM Sinistre s"
                + " JOIN s.contrat c"
                + " JOIN c.client cl"
                + " JOIN cl.utilisateur u"
                + " WHERE s.statut = :statut", Long.class);
        verify(requete).setParameter("statut", StatutSinistre.EN_ANALYSE);
    }
}
