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

import com.assurflow.model.Role;
import com.assurflow.model.Utilisateur;
import com.assurflow.util.JpaUtil;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Recherche des utilisateurs par l'admin : {@code UtilisateurDao.rechercher} et {@code compter}. */
class UtilisateurRechercheDaoTest {

    private static final String WHERE_TEXTE =
            " WHERE (LOWER(u.nom) LIKE :texte OR LOWER(u.prenom) LIKE :texte OR LOWER(u.email) LIKE :texte)";

    private final EntityManager em = mock(EntityManager.class);
    private final UtilisateurDao utilisateurs = new UtilisateurDao();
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
        assertEquals("", UtilisateurDao.where(null, null, null, params));
        assertEquals("", UtilisateurDao.where("  ", null, null, params));
        assertTrue(params.isEmpty());
    }

    @Test
    void laRechercheParTexteIgnoreLaCasse() {
        assertEquals(WHERE_TEXTE, UtilisateurDao.where(" DuPONT ", null, null, params));
        assertEquals(Map.of("texte", "%dupont%"), params);
    }

    @Test
    void filtreParRole() {
        assertEquals(" WHERE u.role = :role", UtilisateurDao.where(null, Role.AGENT, null, params));
        assertEquals(Map.of("role", Role.AGENT), params);
    }

    @Test
    void filtreParEtat() {
        assertEquals(" WHERE u.actif = :actif", UtilisateurDao.where(null, null, false, params));
        assertEquals(Map.of("actif", false), params);
    }

    @Test
    void lesFiltresSeCombinentAvecAnd() {
        String where = UtilisateurDao.where("agent", Role.AGENT, true, params);

        assertEquals(WHERE_TEXTE + " AND u.role = :role AND u.actif = :actif", where);
        assertEquals(3, params.size());
    }

    @Test
    void leTexteSaisiNEstJamaisDansLaRequete() {
        String where = UtilisateurDao.where("' OR 1=1 --", null, null, params);

        assertFalse(where.contains("1=1"));
        assertEquals("%' or 1=1 --%", params.get("texte"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void rechercherPagineEtTrieParNomPuisPrenom() {
        TypedQuery<Utilisateur> requete = mock(TypedQuery.class, RETURNS_SELF);
        when(em.createQuery(anyString(), eq(Utilisateur.class))).thenReturn(requete);
        when(requete.getResultList()).thenReturn(List.of());

        utilisateurs.rechercher(null, Role.AGENT, null, 2, 20);

        verify(em).createQuery("SELECT u FROM Utilisateur u WHERE u.role = :role"
                + " ORDER BY u.nom, u.prenom, u.id", Utilisateur.class);
        verify(requete).setParameter("role", Role.AGENT);
        verify(requete).setFirstResult(40);
        verify(requete).setMaxResults(20);
    }

    @Test
    @SuppressWarnings("unchecked")
    void compterUtiliseLesMemesFiltres() {
        TypedQuery<Long> requete = mock(TypedQuery.class, RETURNS_SELF);
        when(em.createQuery(anyString(), eq(Long.class))).thenReturn(requete);
        when(requete.getSingleResult()).thenReturn(6L);

        assertEquals(6L, utilisateurs.compter("Martin", null, true));
        verify(em).createQuery("SELECT COUNT(u) FROM Utilisateur u" + WHERE_TEXTE
                + " AND u.actif = :actif", Long.class);
        verify(requete).setParameter("texte", "%martin%");
        verify(requete).setParameter("actif", true);
    }
}
