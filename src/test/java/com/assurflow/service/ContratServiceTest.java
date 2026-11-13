package com.assurflow.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
import com.assurflow.dao.ContratDao;
import com.assurflow.dao.GarantieDao;
import com.assurflow.dao.TypeAssuranceDao;
import com.assurflow.dao.UtilisateurDao;
import com.assurflow.model.Client;
import com.assurflow.model.Contrat;
import com.assurflow.model.FrequencePaiement;
import com.assurflow.model.Garantie;
import com.assurflow.model.StatutContrat;
import com.assurflow.model.TypeAssurance;
import com.assurflow.model.Utilisateur;
import com.assurflow.service.dto.ContratDemande;
import com.assurflow.util.JpaUtil;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityTransaction;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ContratServiceTest {

    private final ContratDao contratDao = mock(ContratDao.class);
    private final ClientDao clientDao = mock(ClientDao.class);
    private final TypeAssuranceDao typeAssuranceDao = mock(TypeAssuranceDao.class);
    private final GarantieDao garantieDao = mock(GarantieDao.class);
    private final UtilisateurDao utilisateurDao = mock(UtilisateurDao.class);
    private final EntityTransaction tx = mock(EntityTransaction.class);
    private final ContratService service =
            new ContratService(contratDao, clientDao, typeAssuranceDao, garantieDao, utilisateurDao);

    private final Client client = new Client();
    private final TypeAssurance auto = type(1L, "300");
    private final Garantie vol = garantie(10L, "50");
    private final Garantie incendie = garantie(11L, "25.50");
    /** Garantie active, mais proposée par un autre type d'assurance. */
    private final Garantie garantieAutreType = garantie(12L, "80");

    private static final LocalDate DEBUT = LocalDate.now().plusDays(10);

    @BeforeEach
    void preparer() {
        EntityManager em = mock(EntityManager.class);
        when(em.getTransaction()).thenReturn(tx);
        JpaUtil.bind(em);

        client.setId(5L);
        auto.getGarantiesDisponibles().addAll(Set.of(vol, incendie));
        when(clientDao.findById(5L)).thenReturn(Optional.of(client));
        when(typeAssuranceDao.findAvecGaranties(1L)).thenReturn(Optional.of(auto));
        for (Garantie g : new Garantie[] {vol, incendie, garantieAutreType}) {
            when(garantieDao.findById(g.getId())).thenReturn(Optional.of(g));
        }
        when(contratDao.nextNumero()).thenReturn("CTR-2026-000001");
        when(contratDao.save(any())).thenAnswer(appel -> appel.getArgument(0));
    }

    @AfterEach
    void delier() {
        JpaUtil.unbind();
    }

    private static TypeAssurance type(Long id, String prixBase) {
        TypeAssurance type = new TypeAssurance();
        type.setId(id);
        type.setPrixBase(new BigDecimal(prixBase));
        return type;
    }

    private static Garantie garantie(Long id, String tarif) {
        Garantie garantie = new Garantie();
        garantie.setId(id);
        garantie.setTarifAnnuel(new BigDecimal(tarif));
        return garantie;
    }

    private static ContratDemande demande(Set<Long> garanties, LocalDate debut, LocalDate fin) {
        return new ContratDemande(5L, 1L, garanties, debut, fin, FrequencePaiement.MENSUELLE);
    }

    private void refuse(ContratDemande d, Long agentId, String message) {
        RegleMetierException erreur = assertThrows(RegleMetierException.class, () -> service.creer(d, agentId));
        assertEquals(message, erreur.getMessage());
        verify(contratDao, never()).save(any());
        verify(tx, never()).commit();
    }

    @Test
    void laPrimeEstLePrixDeBasePlusLesTarifsDesGaranties() {
        assertEquals(new BigDecimal("375.50"), service.calculerPrime(auto, Set.of(vol, incendie)));
    }

    @Test
    void laPrimeEstArrondieADeuxDecimales() {
        TypeAssurance type = type(2L, "100.005");
        assertEquals(new BigDecimal("100.01"), service.calculerPrime(type, Set.of()));
    }

    @Test
    void uneDemandeClientCreeUnContratEnAttenteSansAgent() {
        Contrat contrat = service.creer(demande(Set.of(10L, 11L), DEBUT, null), null);

        assertEquals("CTR-2026-000001", contrat.getNumero());
        assertEquals(StatutContrat.EN_ATTENTE, contrat.getStatut());
        assertSame(client, contrat.getClient());
        assertSame(auto, contrat.getTypeAssurance());
        assertEquals(Set.of(vol, incendie), contrat.getGaranties());
        assertEquals(new BigDecimal("375.50"), contrat.getPrime());
        assertEquals(FrequencePaiement.MENSUELLE, contrat.getFrequencePaiement());
        assertNull(contrat.getAgent());
        verify(contratDao).save(contrat);
        verify(tx).commit();
    }

    @Test
    void sansDateDeFinLeContratDureUnAn() {
        LocalDate debut = LocalDate.now().plusMonths(1).withDayOfMonth(1);
        Contrat contrat = service.creer(demande(Set.of(10L), debut, null), null);

        assertEquals(debut.plusYears(1).minusDays(1), contrat.getDateFin());
    }

    @Test
    void uneDateDeFinSaisieEstConservee() {
        LocalDate fin = DEBUT.plusMonths(6);
        assertEquals(fin, service.creer(demande(Set.of(10L), DEBUT, fin), null).getDateFin());
    }

    @Test
    void unContratCreeParUnAgentLuiEstRattache() {
        Utilisateur agent = new Utilisateur();
        agent.setId(3L);
        when(utilisateurDao.findById(3L)).thenReturn(Optional.of(agent));

        assertSame(agent, service.creer(demande(Set.of(10L), DEBUT, null), 3L).getAgent());
    }

    @Test
    void laPrimeEstFigeeSurLeContrat() {
        Contrat contrat = service.creer(demande(Set.of(10L), DEBUT, null), null);
        vol.setTarifAnnuel(new BigDecimal("999"));

        assertEquals(new BigDecimal("350.00"), contrat.getPrime());
    }

    @Test
    void uneGarantieDUnAutreTypeEstRefusee() {
        refuse(demande(Set.of(10L, 12L), DEBUT, null), null, ContratService.GARANTIE_INDISPONIBLE);
    }

    @Test
    void uneGarantieInactiveEstRefusee() {
        incendie.setActif(false);
        refuse(demande(Set.of(11L), DEBUT, null), null, ContratService.GARANTIE_INDISPONIBLE);
    }

    @Test
    void uneGarantieInconnueEstRefusee() {
        when(garantieDao.findById(99L)).thenReturn(Optional.empty());
        refuse(demande(Set.of(99L), DEBUT, null), null, ContratService.GARANTIE_INDISPONIBLE);
    }

    @Test
    void aucuneGarantieEstRefusee() {
        refuse(demande(Set.of(), DEBUT, null), null, ContratService.AUCUNE_GARANTIE);
        refuse(demande(null, DEBUT, null), null, ContratService.AUCUNE_GARANTIE);
    }

    @Test
    void unTypeInactifEstRefuse() {
        auto.setActif(false);
        refuse(demande(Set.of(10L), DEBUT, null), null, ContratService.TYPE_INDISPONIBLE);
    }

    @Test
    void unClientInconnuEstRefuse() {
        ContratDemande d = new ContratDemande(404L, 1L, Set.of(10L), DEBUT, null, FrequencePaiement.ANNUELLE);
        when(clientDao.findById(404L)).thenReturn(Optional.empty());
        refuse(d, null, ContratService.CLIENT_INTROUVABLE);
    }

    @Test
    void uneDateDeFinAvantOuEgaleAuDebutEstRefusee() {
        refuse(demande(Set.of(10L), DEBUT, DEBUT), null, ContratService.DATE_FIN_AVANT_DEBUT);
        refuse(demande(Set.of(10L), DEBUT, DEBUT.minusDays(1)), null, ContratService.DATE_FIN_AVANT_DEBUT);
    }

    @Test
    void uneDemandeClientNePeutPasCommencerDansLePasse() {
        refuse(demande(Set.of(10L), LocalDate.now().minusDays(1), null), null, ContratService.DATE_DEBUT_PASSEE);
    }

    @Test
    void uneDemandeClientPeutCommencerAujourdhui() {
        assertEquals(LocalDate.now(), service.creer(demande(Set.of(10L), LocalDate.now(), null), null).getDateDebut());
    }

    @Test
    void unAgentPeutCreerUnContratQuiACommenceDansLePasse() {
        Utilisateur agent = new Utilisateur();
        agent.setId(3L);
        when(utilisateurDao.findById(3L)).thenReturn(Optional.of(agent));
        LocalDate debut = LocalDate.now().minusMonths(1);

        assertEquals(debut, service.creer(demande(Set.of(10L), debut, null), 3L).getDateDebut());
    }

    @Test
    void uneFrequenceAbsenteEstRefusee() {
        ContratDemande d = new ContratDemande(5L, 1L, Set.of(10L), DEBUT, null, null);
        refuse(d, null, ContratService.FREQUENCE_OBLIGATOIRE);
    }

    @Test
    void estimerPrimeCalculeSansRienEnregistrer() {
        assertEquals(new BigDecimal("375.50"), service.estimerPrime(1L, Set.of(10L, 11L)));
        verify(contratDao, never()).save(any());
        verify(contratDao, never()).nextNumero();
    }

    @Test
    void estimerPrimeAppliqueLesMemesReglesQueLaCreation() {
        RegleMetierException autreType = assertThrows(RegleMetierException.class,
                () -> service.estimerPrime(1L, Set.of(10L, 12L)));
        assertEquals(ContratService.GARANTIE_INDISPONIBLE, autreType.getMessage());

        auto.setActif(false);
        RegleMetierException typeInactif = assertThrows(RegleMetierException.class,
                () -> service.estimerPrime(1L, Set.of(10L)));
        assertEquals(ContratService.TYPE_INDISPONIBLE, typeInactif.getMessage());
    }

    /** Contrat 20 du client 5 (celui de {@link #preparer}). */
    private Contrat contratDuClient5() {
        Contrat contrat = new Contrat();
        contrat.setId(20L);
        contrat.setClient(client);
        when(contratDao.findDetail(20L)).thenReturn(Optional.of(contrat));
        return contrat;
    }

    @Test
    void unClientVoitSonContrat() {
        Contrat contrat = contratDuClient5();
        assertEquals(Optional.of(contrat), service.contratDuClient(20L, 5L));
    }

    @Test
    void leContratDUnAutreClientEstIntrouvable() {
        contratDuClient5();
        assertTrue(service.contratDuClient(20L, 6L).isEmpty());
        assertTrue(service.contratDuClient(20L, null).isEmpty());
    }

    @Test
    void unContratInexistantEstIntrouvable() {
        when(contratDao.findDetail(404L)).thenReturn(Optional.empty());
        assertTrue(service.contratDuClient(404L, 5L).isEmpty());
    }

    @Test
    void contratsDuClientInterrogeLeDao() {
        Contrat contrat = new Contrat();
        when(contratDao.findByClient(5L)).thenReturn(List.of(contrat));
        assertEquals(List.of(contrat), service.contratsDuClient(5L));
    }

    private static Contrat contrat(StatutContrat statut, LocalDate fin) {
        Contrat contrat = new Contrat();
        contrat.setStatut(statut);
        contrat.setDateFin(fin);
        return contrat;
    }

    @Test
    void unContratActifAMoinsDe60JoursDeSaFinEstRenouvelable() {
        LocalDate aujourdhui = LocalDate.of(2026, 11, 12);
        assertTrue(service.estRenouvelable(contrat(StatutContrat.ACTIF, aujourdhui.plusDays(60)), aujourdhui));
        assertTrue(service.estRenouvelable(contrat(StatutContrat.ACTIF, aujourdhui.plusDays(5)), aujourdhui));
    }

    @Test
    void unContratActifLoinDeSaFinOuNonActifNEstPasRenouvelable() {
        LocalDate aujourdhui = LocalDate.of(2026, 11, 12);
        assertFalse(service.estRenouvelable(contrat(StatutContrat.ACTIF, aujourdhui.plusDays(61)), aujourdhui));
        for (StatutContrat statut : new StatutContrat[] {
                StatutContrat.EN_ATTENTE, StatutContrat.SUSPENDU, StatutContrat.RESILIE, StatutContrat.EXPIRE}) {
            assertFalse(service.estRenouvelable(contrat(statut, aujourdhui.plusDays(5)), aujourdhui));
        }
    }
}
