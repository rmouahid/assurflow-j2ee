package com.assurflow.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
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
import com.assurflow.service.dto.PersonnelDemande;
import com.assurflow.service.dto.ProfilDemande;
import com.assurflow.util.JpaUtil;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityTransaction;
import java.time.LocalDate;
import java.util.Optional;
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

    private static Utilisateur compte(boolean actif, Role role) {
        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setId(7L);
        utilisateur.setEmail("jean@mail.fr");
        utilisateur.setMotDePasseHash(BCrypt.hashpw("secret123", BCrypt.gensalt(4)));
        utilisateur.setRole(role);
        utilisateur.setActif(actif);
        return utilisateur;
    }

    @Test
    void authentifierRenvoieLUtilisateurQuandLesIdentifiantsSontBons() {
        Utilisateur utilisateur = compte(true, Role.AGENT);
        when(utilisateurDao.findByEmail("Jean@Mail.fr")).thenReturn(Optional.of(utilisateur));

        assertSame(utilisateur, service.authentifier("Jean@Mail.fr", "secret123"));
    }

    @Test
    void unEmailInconnuEtUnMauvaisMotDePasseDonnentExactementLeMemeMessage() {
        when(utilisateurDao.findByEmail("inconnu@mail.fr")).thenReturn(Optional.empty());
        when(utilisateurDao.findByEmail("jean@mail.fr")).thenReturn(Optional.of(compte(true, Role.CLIENT)));

        RegleMetierException inconnu = assertThrows(RegleMetierException.class,
                () -> service.authentifier("inconnu@mail.fr", "secret123"));
        RegleMetierException faux = assertThrows(RegleMetierException.class,
                () -> service.authentifier("jean@mail.fr", "mauvais"));

        assertEquals("E-mail ou mot de passe incorrect.", inconnu.getMessage());
        assertEquals(inconnu.getMessage(), faux.getMessage());
    }

    @Test
    void unMotDePasseAbsentEstUnMauvaisMotDePasse() {
        when(utilisateurDao.findByEmail("jean@mail.fr")).thenReturn(Optional.of(compte(true, Role.CLIENT)));

        RegleMetierException erreur = assertThrows(RegleMetierException.class,
                () -> service.authentifier("jean@mail.fr", null));

        assertEquals("E-mail ou mot de passe incorrect.", erreur.getMessage());
    }

    @Test
    void unCompteDesactiveAvecLeBonMotDePasseEstRefuseAvecUnMessageDedie() {
        when(utilisateurDao.findByEmail("jean@mail.fr")).thenReturn(Optional.of(compte(false, Role.CLIENT)));

        RegleMetierException erreur = assertThrows(RegleMetierException.class,
                () -> service.authentifier("jean@mail.fr", "secret123"));

        assertEquals("Ce compte est désactivé.", erreur.getMessage());
    }

    @Test
    void unCompteDesactiveAvecUnMauvaisMotDePasseNeRevelePasQuIlEstDesactive() {
        when(utilisateurDao.findByEmail("jean@mail.fr")).thenReturn(Optional.of(compte(false, Role.CLIENT)));

        RegleMetierException erreur = assertThrows(RegleMetierException.class,
                () -> service.authentifier("jean@mail.fr", "mauvais"));

        assertEquals("E-mail ou mot de passe incorrect.", erreur.getMessage());
    }

    /** Client existant : un compte {@code jean@mail.fr} et son profil. */
    private Client clientExistant() {
        Utilisateur utilisateur = compte(true, Role.CLIENT);
        utilisateur.setNom("Dupont");
        utilisateur.setPrenom("Jean");
        utilisateur.setTelephone("0600000000");
        Client client = new Client();
        client.setId(42L);
        client.setUtilisateur(utilisateur);
        client.setNumeroClient("CLI-000001");
        client.setAdresse("1 rue de la Paix");
        client.setCodePostal("95000");
        client.setVille("Cergy");
        client.setDateNaissance(LocalDate.of(2000, 1, 15));
        when(clientDao.findById(42L)).thenReturn(Optional.of(client));
        return client;
    }

    @Test
    void modifierProfilMetAJourLesInformationsPersonnellesSansEspacesAutour() {
        Client client = clientExistant();

        Client modifie = service.modifierProfil(42L, new ProfilDemande(
                " Martin ", " Paul ", " 07 11 22 33 44 ", " 8 avenue Foch ", " 69003 ", " Lyon ",
                LocalDate.of(1990, 3, 4)));

        assertSame(client, modifie);
        assertEquals("Martin", client.getUtilisateur().getNom());
        assertEquals("Paul", client.getUtilisateur().getPrenom());
        assertEquals("07 11 22 33 44", client.getUtilisateur().getTelephone());
        assertEquals("8 avenue Foch", client.getAdresse());
        assertEquals("69003", client.getCodePostal());
        assertEquals("Lyon", client.getVille());
        assertEquals(LocalDate.of(1990, 3, 4), client.getDateNaissance());
        verify(tx).commit();
    }

    @Test
    void modifierProfilNeChangeNiLEmailNiLeMotDePasseNiLeRoleNiLeNumeroClient() {
        Client client = clientExistant();
        String hash = client.getUtilisateur().getMotDePasseHash();

        service.modifierProfil(42L, new ProfilDemande("Martin", "Paul", null, "8 avenue Foch", "69003", "Lyon",
                LocalDate.of(1990, 3, 4)));

        assertEquals("jean@mail.fr", client.getUtilisateur().getEmail());
        assertEquals(hash, client.getUtilisateur().getMotDePasseHash());
        assertEquals(Role.CLIENT, client.getUtilisateur().getRole());
        assertTrue(client.getUtilisateur().isActif());
        assertEquals("CLI-000001", client.getNumeroClient());
    }

    @Test
    void modifierProfilEffaceLeTelephoneQuandIlEstVide() {
        Client client = clientExistant();

        service.modifierProfil(42L, new ProfilDemande("Dupont", "Jean", "   ", "1 rue de la Paix", "95000",
                "Cergy", LocalDate.of(2000, 1, 15)));

        assertNull(client.getUtilisateur().getTelephone());
    }

    @Test
    void modifierProfilRefuseUnClientInconnuEtNEnregistreRien() {
        when(clientDao.findById(99L)).thenReturn(Optional.empty());

        RegleMetierException erreur = assertThrows(RegleMetierException.class,
                () -> service.modifierProfil(99L, new ProfilDemande("Martin", "Paul", null, "8 avenue Foch",
                        "69003", "Lyon", LocalDate.of(1990, 3, 4))));

        assertEquals("Profil client introuvable.", erreur.getMessage());
        verify(utilisateurDao, never()).save(any());
        verify(tx, never()).commit();
    }

    @Test
    void profilDuClientInterrogeLeDao() {
        Client client = clientExistant();

        assertSame(client, service.profilDuClient(42L).orElseThrow());
        when(clientDao.findById(1L)).thenReturn(Optional.empty());
        assertTrue(service.profilDuClient(1L).isEmpty());
    }

    @Test
    void clientIdDeRenvoieLeProfilDUnClientEtRienPourUnAgent() {
        Client profil = new Client();
        profil.setId(42L);
        when(clientDao.findByUtilisateurId(7L)).thenReturn(Optional.of(profil));

        assertEquals(42L, service.clientIdDe(compte(true, Role.CLIENT)));
        assertNull(service.clientIdDe(compte(true, Role.AGENT)));
        assertNull(service.clientIdDe(compte(true, Role.ADMIN)));
        verify(clientDao).findByUtilisateurId(7L);
    }

    @Test
    void changerMotDePasseEnregistreUnNouveauHashDifferentEtVerifiable() {
        Utilisateur utilisateur = compte(true, Role.CLIENT);
        String ancienHash = utilisateur.getMotDePasseHash();
        when(utilisateurDao.findById(7L)).thenReturn(Optional.of(utilisateur));

        service.changerMotDePasse(7L, "secret123", "nouveau456");

        String hash = utilisateur.getMotDePasseHash();
        assertNotEquals(ancienHash, hash);
        assertNotEquals("nouveau456", hash);
        assertTrue(BCrypt.checkpw("nouveau456", hash));
        assertFalse(BCrypt.checkpw("secret123", hash));
        verify(utilisateurDao).save(utilisateur);
        verify(tx).commit();
    }

    @Test
    void changerMotDePasseRefuseUnAncienMotDePasseFauxEtNEnregistreRien() {
        Utilisateur utilisateur = compte(true, Role.CLIENT);
        String ancienHash = utilisateur.getMotDePasseHash();
        when(utilisateurDao.findById(7L)).thenReturn(Optional.of(utilisateur));

        RegleMetierException erreur = assertThrows(RegleMetierException.class,
                () -> service.changerMotDePasse(7L, "mauvais1", "nouveau456"));

        assertEquals("L'ancien mot de passe est incorrect.", erreur.getMessage());
        assertEquals(ancienHash, utilisateur.getMotDePasseHash());
        verify(utilisateurDao, never()).save(any());
        verify(tx, never()).commit();
    }

    @Test
    void apresLeChangementLaConnexionMarcheAvecLeNouveauEtEchoueAvecLAncien() {
        Utilisateur utilisateur = compte(true, Role.CLIENT);
        when(utilisateurDao.findById(7L)).thenReturn(Optional.of(utilisateur));
        when(utilisateurDao.findByEmail("jean@mail.fr")).thenReturn(Optional.of(utilisateur));

        service.changerMotDePasse(7L, "secret123", "nouveau456");

        assertSame(utilisateur, service.authentifier("jean@mail.fr", "nouveau456"));
        assertThrows(RegleMetierException.class, () -> service.authentifier("jean@mail.fr", "secret123"));
    }

    @Test
    void changerMotDePasseRefuseUnCompteInconnu() {
        when(utilisateurDao.findById(99L)).thenReturn(Optional.empty());

        RegleMetierException erreur = assertThrows(RegleMetierException.class,
                () -> service.changerMotDePasse(99L, "secret123", "nouveau456"));

        assertEquals("Compte introuvable.", erreur.getMessage());
        verify(utilisateurDao, never()).save(any());
    }

    private static PersonnelDemande personnel(Role role) {
        return new PersonnelDemande(" Lea.Durand@AssurFlow.fr ", " Durand ", "Léa", null, role, "agent2026");
    }

    @Test
    void creerPersonnelCreeUnAgentActifAvecSonMotDePasseHache() {
        Utilisateur agent = service.creerPersonnel(personnel(Role.AGENT));

        assertEquals("lea.durand@assurflow.fr", agent.getEmail());
        assertEquals("Durand", agent.getNom());
        assertEquals(Role.AGENT, agent.getRole());
        assertTrue(agent.isActif());
        assertTrue(BCrypt.checkpw("agent2026", agent.getMotDePasseHash()));
        verify(utilisateurDao).save(agent);
        verify(tx).commit();
    }

    @Test
    void creerPersonnelRefuseLeRoleClient() {
        RegleMetierException erreur = assertThrows(RegleMetierException.class,
                () -> service.creerPersonnel(personnel(Role.CLIENT)));

        assertEquals("Le rôle choisi n'est pas valide.", erreur.getMessage());
        verify(utilisateurDao, never()).save(any());
    }

    @Test
    void creerPersonnelRefuseUnEmailDejaPris() {
        when(utilisateurDao.existsByEmail("lea.durand@assurflow.fr")).thenReturn(true);

        RegleMetierException erreur = assertThrows(RegleMetierException.class,
                () -> service.creerPersonnel(personnel(Role.ADMIN)));

        assertEquals("Un compte existe déjà avec cet e-mail.", erreur.getMessage());
        verify(utilisateurDao, never()).save(any());
        verify(tx, never()).commit();
    }

    @Test
    void changerRoleFaitPasserUnAgentAdmin() {
        Utilisateur agent = compte(true, Role.AGENT);
        when(utilisateurDao.findById(7L)).thenReturn(Optional.of(agent));

        service.changerRole(1L, 7L, Role.ADMIN);

        assertEquals(Role.ADMIN, agent.getRole());
        verify(utilisateurDao).save(agent);
        verify(tx).commit();
    }

    @Test
    void unAdminNePeutPasChangerSonPropreRole() {
        RegleMetierException erreur = assertThrows(RegleMetierException.class,
                () -> service.changerRole(7L, 7L, Role.AGENT));

        assertEquals("Vous ne pouvez pas modifier votre propre rôle.", erreur.getMessage());
        verify(utilisateurDao, never()).save(any());
    }

    @Test
    void leRoleDUnClientNeChangePas() {
        Utilisateur client = compte(true, Role.CLIENT);
        when(utilisateurDao.findById(7L)).thenReturn(Optional.of(client));

        RegleMetierException erreur = assertThrows(RegleMetierException.class,
                () -> service.changerRole(1L, 7L, Role.AGENT));

        assertEquals("Le rôle d'un client ne peut pas être modifié.", erreur.getMessage());
        assertEquals(Role.CLIENT, client.getRole());
        verify(utilisateurDao, never()).save(any());
    }

    @Test
    void onNePeutPasDonnerLeRoleClient() {
        RegleMetierException erreur = assertThrows(RegleMetierException.class,
                () -> service.changerRole(1L, 7L, Role.CLIENT));

        assertEquals("Le rôle choisi n'est pas valide.", erreur.getMessage());
    }

    @Test
    void unAdminNePeutPasDesactiverSonPropreCompte() {
        RegleMetierException erreur = assertThrows(RegleMetierException.class,
                () -> service.changerEtat(7L, 7L, false));

        assertEquals("Vous ne pouvez pas désactiver votre propre compte.", erreur.getMessage());
        verify(utilisateurDao, never()).save(any());
    }

    @Test
    void unCompteDesactiveNePeutPlusSeConnecter() {
        Utilisateur agent = compte(true, Role.AGENT);
        when(utilisateurDao.findById(7L)).thenReturn(Optional.of(agent));
        when(utilisateurDao.findByEmail("jean@mail.fr")).thenReturn(Optional.of(agent));

        service.changerEtat(1L, 7L, false);

        assertFalse(agent.isActif());
        RegleMetierException erreur = assertThrows(RegleMetierException.class,
                () -> service.authentifier("jean@mail.fr", "secret123"));
        assertEquals("Ce compte est désactivé.", erreur.getMessage());
    }

    @Test
    void changerEtatRefuseUnCompteInconnu() {
        when(utilisateurDao.findById(99L)).thenReturn(Optional.empty());

        RegleMetierException erreur = assertThrows(RegleMetierException.class,
                () -> service.changerEtat(1L, 99L, true));

        assertEquals("Compte introuvable.", erreur.getMessage());
    }
}
