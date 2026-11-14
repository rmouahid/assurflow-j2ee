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

import com.assurflow.model.Contrat;
import com.assurflow.model.StatutContrat;
import com.assurflow.service.dto.ContratFiltre;
import com.assurflow.util.JpaUtil;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Recherche des contrats : {@code ContratDao.rechercher} et {@code compter}. */
class ContratRechercheDaoTest {

    private static final String TEXTE = " WHERE (LOWER(c.numero) LIKE :texte"
            + " OR LOWER(cl.numeroClient) LIKE :texte"
            + " OR LOWER(CONCAT(u.prenom, ' ', u.nom)) LIKE :texte"
            + " OR LOWER(CONCAT(u.nom, ' ', u.prenom)) LIKE :texte)";
    private static final LocalDate DU = LocalDate.of(2026, 1, 1);
    private static final LocalDate AU = LocalDate.of(2026, 6, 30);

    private final EntityManager em = mock(EntityManager.class);
    private final ContratDao contrats = new ContratDao();

    @BeforeEach
    void lier() {
        JpaUtil.bind(em);
    }

    @AfterEach
    void delier() {
        JpaUtil.unbind();
    }

    private static ContratDao.Criteres criteres(String texte, Long typeId, StatutContrat statut,
                                                LocalDate du, LocalDate au) {
        return ContratDao.criteres(new ContratFiltre(texte, typeId, statut, du, au));
    }

    @Test
    void unFiltreVideNAjouteAucuneCondition() {
        ContratDao.Criteres c = ContratDao.criteres(ContratFiltre.vide());
        assertEquals("", c.where());
        assertTrue(c.parametres().isEmpty());
    }

    @Test
    void unTexteVideOuBlancEstIgnore() {
        assertEquals("", criteres("", null, null, null, null).where());
        assertEquals("", criteres("   ", null, null, null, null).where());
    }

    @Test
    void leTexteChercheDansNumerosNomEtPrenomSansCasse() {
        ContratDao.Criteres c = criteres("  DuPont ", null, null, null, null);
        assertEquals(TEXTE, c.where());
        assertEquals(Map.of("texte", "%dupont%"), c.parametres());
    }

    @Test
    void filtreParType() {
        ContratDao.Criteres c = criteres(null, 3L, null, null, null);
        assertEquals(" WHERE c.typeAssurance.id = :typeId", c.where());
        assertEquals(Map.of("typeId", 3L), c.parametres());
    }

    @Test
    void filtreParStatut() {
        ContratDao.Criteres c = criteres(null, null, StatutContrat.ACTIF, null, null);
        assertEquals(" WHERE c.statut = :statut", c.where());
        assertEquals(Map.of("statut", StatutContrat.ACTIF), c.parametres());
    }

    @Test
    void filtreParDebutApres() {
        ContratDao.Criteres c = criteres(null, null, null, DU, null);
        assertEquals(" WHERE c.dateDebut >= :debutApres", c.where());
        assertEquals(Map.of("debutApres", DU), c.parametres());
    }

    @Test
    void filtreParDebutAvant() {
        ContratDao.Criteres c = criteres(null, null, null, null, AU);
        assertEquals(" WHERE c.dateDebut <= :debutAvant", c.where());
        assertEquals(Map.of("debutAvant", AU), c.parametres());
    }

    @Test
    void deuxFiltresSontCombinesAvecAnd() {
        ContratDao.Criteres c = criteres(null, 3L, StatutContrat.SUSPENDU, null, null);
        assertEquals(" WHERE c.typeAssurance.id = :typeId AND c.statut = :statut", c.where());
        assertEquals(Map.of("typeId", 3L, "statut", StatutContrat.SUSPENDU), c.parametres());
    }

    @Test
    void tousLesFiltresEnsemble() {
        ContratDao.Criteres c = criteres("ctr-2026", 2L, StatutContrat.ACTIF, DU, AU);
        assertEquals(TEXTE + " AND c.typeAssurance.id = :typeId AND c.statut = :statut"
                + " AND c.dateDebut >= :debutApres AND c.dateDebut <= :debutAvant", c.where());
        assertEquals(5, c.parametres().size());
    }

    @Test
    void laValeurSaisieNEstJamaisDansLaRequete() {
        ContratDao.Criteres c = criteres("' OR 1=1 --", null, null, null, null);
        assertFalse(c.where().contains("1=1"));
        assertEquals("%' or 1=1 --%", c.parametres().get("texte"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void rechercherPagineEtTrieDuPlusRecentAuPlusAncien() {
        TypedQuery<Contrat> requete = mock(TypedQuery.class, RETURNS_SELF);
        when(em.createQuery(anyString(), eq(Contrat.class))).thenReturn(requete);
        when(requete.getResultList()).thenReturn(List.of());

        contrats.rechercher(new ContratFiltre(null, null, StatutContrat.ACTIF, null, null), 2, 20);

        verify(em).createQuery("SELECT c FROM Contrat c"
                + " JOIN FETCH c.client cl"
                + " JOIN FETCH cl.utilisateur u"
                + " JOIN FETCH c.typeAssurance t"
                + " WHERE c.statut = :statut"
                + " ORDER BY c.dateCreation DESC, c.id DESC", Contrat.class);
        verify(requete).setParameter("statut", StatutContrat.ACTIF);
        verify(requete).setFirstResult(40);
        verify(requete).setMaxResults(20);
    }

    @Test
    @SuppressWarnings("unchecked")
    void compterUtiliseLesMemesFiltres() {
        TypedQuery<Long> requete = mock(TypedQuery.class, RETURNS_SELF);
        when(em.createQuery(anyString(), eq(Long.class))).thenReturn(requete);
        when(requete.getSingleResult()).thenReturn(42L);

        assertEquals(42L, contrats.compter(new ContratFiltre(null, 3L, null, null, null)));
        verify(em).createQuery("SELECT COUNT(c) FROM Contrat c"
                + " JOIN c.client cl"
                + " JOIN cl.utilisateur u"
                + " WHERE c.typeAssurance.id = :typeId", Long.class);
        verify(requete).setParameter("typeId", 3L);
    }
}
