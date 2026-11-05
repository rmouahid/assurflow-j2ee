package com.assurflow.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.assurflow.dao.ClientDao;
import com.assurflow.dao.UtilisateurDao;
import com.assurflow.model.Client;
import com.assurflow.model.Role;
import com.assurflow.model.Utilisateur;
import com.assurflow.service.dto.InscriptionDemande;
import com.assurflow.util.JpaUtil;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityTransaction;
import java.time.LocalDate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mindrot.jbcrypt.BCrypt;

class CompteServiceTest {

    private final UtilisateurDao utilisateurDao = mock(UtilisateurDao.class);
    private final ClientDao clientDao = mock(ClientDao.class);
    private final EntityTransaction tx = mock(EntityTransaction.class);
    private final CompteService service = new CompteService(utilisateurDao, clientDao);

    @BeforeEach
    void lier() {
        EntityManager em = mock(EntityManager.class);
        when(em.getTransaction()).thenReturn(tx);
        JpaUtil.bind(em);
        when(clientDao.nextNumero()).thenReturn("CLI-000001");
        when(clientDao.save(any())).thenAnswer(appel -> appel.getArgument(0));
    }

    @AfterEach
    void delier() {
        JpaUtil.unbind();
    }

    private static InscriptionDemande demande(String email) {
        return new InscriptionDemande(email, "secret123", " Dupont ", "Jean", "  ", "1 rue de la Paix",
                "95000", "Cergy", LocalDate.of(2000, 1, 15));
    }

    @Test
    void inscrireClientCreeUnUtilisateurClientEtSonProfil() {
        Client client = service.inscrireClient(demande("  Jean.Dupont@Mail.FR "));
        Utilisateur utilisateur = client.getUtilisateur();

        assertEquals("jean.dupont@mail.fr", utilisateur.getEmail());
        assertEquals(Role.CLIENT, utilisateur.getRole());
        assertTrue(utilisateur.isActif());
        assertEquals("Dupont", utilisateur.getNom());
        assertNull(utilisateur.getTelephone());
        assertEquals("CLI-000001", client.getNumeroClient());
        verify(utilisateurDao).save(utilisateur);
        verify(tx).commit();
    }

    @Test
    void leMotDePasseEstHacheEnBcryptJamaisEnClair() {
        String hash = service.inscrireClient(demande("jean@mail.fr")).getUtilisateur().getMotDePasseHash();

        assertNotEquals("secret123", hash);
        assertTrue(hash.startsWith("$2a$10$"));
        assertEquals(60, hash.length());
        assertTrue(BCrypt.checkpw("secret123", hash));
    }

    @Test
    void unEmailDejaPrisEstRefuseEtRienNEstEnregistre() {
        when(utilisateurDao.existsByEmail("jean@mail.fr")).thenReturn(true);

        RegleMetierException erreur = assertThrows(RegleMetierException.class,
                () -> service.inscrireClient(demande("JEAN@mail.fr")));

        assertEquals("Un compte existe déjà avec cet e-mail.", erreur.getMessage());
        verify(utilisateurDao, never()).save(any());
        verify(tx, never()).commit();
    }

    @Test
    void emailExisteInterrogeLeDao() {
        when(utilisateurDao.existsByEmail("Jean@Mail.fr")).thenReturn(true);
        assertTrue(service.emailExiste("Jean@Mail.fr"));
    }

    @Test
    void normaliserEmail() {
        assertEquals("a@b.fr", CompteService.normaliserEmail("  A@B.FR "));
    }
}
