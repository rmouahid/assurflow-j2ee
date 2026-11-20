package com.assurflow.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.assurflow.dao.ContratDao;
import com.assurflow.dao.HistoriqueStatutSinistreDao;
import com.assurflow.dao.SinistreDao;
import com.assurflow.model.Client;
import com.assurflow.model.Contrat;
import com.assurflow.model.Garantie;
import com.assurflow.model.HistoriqueStatutSinistre;
import com.assurflow.model.Sinistre;
import com.assurflow.model.StatutContrat;
import com.assurflow.model.StatutSinistre;
import com.assurflow.model.TypeSinistre;
import com.assurflow.model.Utilisateur;
import com.assurflow.service.dto.SinistreDemande;
import com.assurflow.util.JpaUtil;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityTransaction;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

class SinistreServiceTest {

    private static final LocalDate AUJOURDHUI = LocalDate.of(2026, 11, 19);
    private static final String DESCRIPTION = "  Choc arrière au feu rouge, pare-chocs enfoncé.  ";

    private final SinistreDao sinistreDao = mock(SinistreDao.class);
    private final ContratDao contratDao = mock(ContratDao.class);
    private final HistoriqueStatutSinistreDao historiqueDao = mock(HistoriqueStatutSinistreDao.class);
    private final EntityTransaction tx = mock(EntityTransaction.class);
    private final SinistreService service = new SinistreService(sinistreDao, contratDao, historiqueDao);

    private Utilisateur utilisateurClient;
    private Contrat contrat;

    /** Contrat 10 du client 42, actif sur 2026, avec la garantie 5. */
    @BeforeEach
    void preparer() {
        EntityManager em = mock(EntityManager.class);
        when(em.getTransaction()).thenReturn(tx);
        JpaUtil.bind(em);
        when(sinistreDao.nextNumero()).thenReturn("SIN-2026-000001");

        utilisateurClient = new Utilisateur();
        utilisateurClient.setId(3L);
        Client client = new Client();
        client.setId(42L);
        client.setUtilisateur(utilisateurClient);
        Garantie garantie = new Garantie();
        garantie.setId(5L);

        contrat = new Contrat();
        contrat.setId(10L);
        contrat.setClient(client);
        contrat.setStatut(StatutContrat.ACTIF);
        contrat.setDateDebut(LocalDate.of(2026, 1, 1));
        contrat.setDateFin(LocalDate.of(2026, 12, 31));
        contrat.setGaranties(new HashSet<>(Set.of(garantie)));
        when(contratDao.findDetail(10L)).thenReturn(Optional.of(contrat));
    }

    @AfterEach
    void delier() {
        JpaUtil.unbind();
    }

    private static SinistreDemande demande(Long contratId, Long garantieId, LocalDate date) {
        return new SinistreDemande(contratId, garantieId, TypeSinistre.ACCIDENT, date,
                new BigDecimal("850.00"), DESCRIPTION);
    }

    private Sinistre declarer(Long clientId, SinistreDemande d) {
        return service.declarer(clientId, d, AUJOURDHUI);
    }

    private void verifierRienDEnregistre() {
        verify(sinistreDao, never()).save(any());
        verify(historiqueDao, never()).save(any());
        verify(tx, never()).commit();
    }

    @Test
    void declarerCreeUnSinistreDeclareAvecSonNumero() {
        Sinistre sinistre = declarer(42L, demande(10L, 5L, LocalDate.of(2026, 11, 2)));

        assertEquals("SIN-2026-000001", sinistre.getNumero());
        assertEquals(StatutSinistre.DECLARE, sinistre.getStatut());
        assertSame(contrat, sinistre.getContrat());
        assertEquals(5L, sinistre.getGarantie().getId());
        assertEquals(TypeSinistre.ACCIDENT, sinistre.getTypeSinistre());
        assertEquals(new BigDecimal("850.00"), sinistre.getMontantEstime());
        assertEquals("Choc arrière au feu rouge, pare-chocs enfoncé.", sinistre.getDescription());
        assertNotNull(sinistre.getDateDeclaration());
        verify(sinistreDao).save(sinistre);
        verify(tx).commit();
    }

    @Test
    void laDeclarationCreeLaPremiereLigneDHistorique() {
        Sinistre sinistre = declarer(42L, demande(10L, 5L, LocalDate.of(2026, 11, 2)));

        ArgumentCaptor<HistoriqueStatutSinistre> ligne = ArgumentCaptor.forClass(HistoriqueStatutSinistre.class);
        verify(historiqueDao).save(ligne.capture());
        assertSame(sinistre, ligne.getValue().getSinistre());
        assertNull(ligne.getValue().getAncienStatut());
        assertEquals(StatutSinistre.DECLARE, ligne.getValue().getNouveauStatut());
        assertSame(utilisateurClient, ligne.getValue().getAuteur());
    }

    @Test
    void leContratDUnAutreClientEstRefuseCommeSIlNExistaitPas() {
        RegleMetierException autreClient = assertThrows(RegleMetierException.class,
                () -> declarer(99L, demande(10L, 5L, LocalDate.of(2026, 11, 2))));
        RegleMetierException inexistant = assertThrows(RegleMetierException.class,
                () -> declarer(42L, demande(11L, 5L, LocalDate.of(2026, 11, 2))));

        assertEquals("Contrat introuvable.", autreClient.getMessage());
        assertEquals(inexistant.getMessage(), autreClient.getMessage());
        verifierRienDEnregistre();
    }

    @ParameterizedTest
    @EnumSource(value = StatutContrat.class, names = {"EN_ATTENTE", "SUSPENDU", "EXPIRE", "RESILIE"})
    void unContratNonActifEstRefuse(StatutContrat statut) {
        contrat.setStatut(statut);

        RegleMetierException erreur = assertThrows(RegleMetierException.class,
                () -> declarer(42L, demande(10L, 5L, LocalDate.of(2026, 11, 2))));

        assertEquals("Un sinistre ne peut être déclaré que sur un contrat actif.", erreur.getMessage());
        verifierRienDEnregistre();
    }

    @Test
    void uneGarantieQuiNEstPasDansLeContratEstRefusee() {
        RegleMetierException erreur = assertThrows(RegleMetierException.class,
                () -> declarer(42L, demande(10L, 6L, LocalDate.of(2026, 11, 2))));

        assertEquals("Cette garantie ne fait pas partie du contrat.", erreur.getMessage());
        verifierRienDEnregistre();
    }

    @ParameterizedTest
    @ValueSource(strings = {"2025-12-31", "2026-11-20"})
    void uneDateAvantLeContratOuDansLeFuturEstRefusee(String date) {
        RegleMetierException erreur = assertThrows(RegleMetierException.class,
                () -> declarer(42L, demande(10L, 5L, LocalDate.parse(date))));

        assertEquals("La date doit être comprise dans la période du contrat et ne pas être future.",
                erreur.getMessage());
        verifierRienDEnregistre();
    }

    @Test
    void uneDateApresLaFinDuContratEstRefusee() {
        contrat.setDateFin(LocalDate.of(2026, 6, 30));

        assertThrows(RegleMetierException.class,
                () -> declarer(42L, demande(10L, 5L, LocalDate.of(2026, 7, 1))));
        verifierRienDEnregistre();
    }

    @Test
    void lePremierJourDuContratEtAujourdhuiSontAcceptes() {
        assertEquals(StatutSinistre.DECLARE,
                declarer(42L, demande(10L, 5L, LocalDate.of(2026, 1, 1))).getStatut());
        assertEquals(StatutSinistre.DECLARE, declarer(42L, demande(10L, 5L, AUJOURDHUI)).getStatut());
    }

    @Test
    void seulsLesContratsActifsDuClientPermettentDeDeclarer() {
        Contrat enAttente = new Contrat();
        enAttente.setStatut(StatutContrat.EN_ATTENTE);
        Contrat suspendu = new Contrat();
        suspendu.setStatut(StatutContrat.SUSPENDU);
        when(contratDao.findByClient(42L)).thenReturn(List.of(enAttente, contrat, suspendu));

        assertEquals(List.of(contrat), service.contratsDeclarables(42L));
    }

    @Test
    void sansClientAucunContratNEstDeclarable() {
        assertEquals(List.of(), service.contratsDeclarables(null));
        verify(contratDao, never()).findByClient(any());
    }
}
