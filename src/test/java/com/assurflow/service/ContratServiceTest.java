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
import static org.mockito.Mockito.verifyNoInteractions;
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
    private final PaiementService paiementService = mock(PaiementService.class);
    private final EntityTransaction tx = mock(EntityTransaction.class);
    private final ContratService service =
            new ContratService(contratDao, clientDao, typeAssuranceDao, garantieDao, utilisateurDao, paiementService);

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

    // --- Transitions de statut (#59) ---------------------------------------------------

    private static final String MOTIF = "Dossier incomplet";

    /** Contrat 30 au statut donné, enregistré dans le DAO simulé. */
    private Contrat contratAuStatut(StatutContrat statut) {
        Contrat c = new Contrat();
        c.setId(30L);
        c.setStatut(statut);
        when(contratDao.findById(30L)).thenReturn(Optional.of(c));
        return c;
    }

    private Utilisateur agent3() {
        Utilisateur agent = new Utilisateur();
        agent.setId(3L);
        when(utilisateurDao.findById(3L)).thenReturn(Optional.of(agent));
        return agent;
    }

    /** La transition est refusée avec ce message, et rien n'est modifié ni enregistré. */
    private void transitionRefusee(Contrat c, org.junit.jupiter.api.function.Executable action, String message) {
        StatutContrat avant = c.getStatut();
        String motifAvant = c.getMotifStatut();
        RegleMetierException erreur = assertThrows(RegleMetierException.class, action);
        assertEquals(message, erreur.getMessage());
        assertEquals(avant, c.getStatut());
        assertEquals(motifAvant, c.getMotifStatut());
        verify(contratDao, never()).save(any());
        verifyNoInteractions(paiementService);
    }

    @Test
    void activerPasseEnAttenteAActifEtGenereLesEcheances() {
        Contrat c = contratAuStatut(StatutContrat.EN_ATTENTE);
        Utilisateur agent = agent3();

        service.activer(30L, 3L);

        assertEquals(StatutContrat.ACTIF, c.getStatut());
        assertSame(agent, c.getAgent());
        verify(paiementService).genererEcheances(c);
        verify(contratDao).save(c);
        verify(tx).commit();
    }

    @Test
    void activerGardeLAgentQuiACreeLeContrat() {
        Contrat c = contratAuStatut(StatutContrat.EN_ATTENTE);
        Utilisateur createur = new Utilisateur();
        c.setAgent(createur);

        service.activer(30L, 3L);

        assertSame(createur, c.getAgent());
    }

    @Test
    void refuserPasseEnAttenteAResilieAvecLeMotif() {
        Contrat c = contratAuStatut(StatutContrat.EN_ATTENTE);
        agent3();

        service.refuser(30L, 3L, "  " + MOTIF + "  ");

        assertEquals(StatutContrat.RESILIE, c.getStatut());
        assertEquals(MOTIF, c.getMotifStatut());
        verify(contratDao).save(c);
    }

    @Test
    void suspendrePasseActifASuspenduAvecLeMotif() {
        Contrat c = contratAuStatut(StatutContrat.ACTIF);

        service.suspendre(30L, 3L, "Impayés répétés");

        assertEquals(StatutContrat.SUSPENDU, c.getStatut());
        assertEquals("Impayés répétés", c.getMotifStatut());
    }

    @Test
    void reactiverPasseSuspenduAActifEtEffaceLeMotif() {
        Contrat c = contratAuStatut(StatutContrat.SUSPENDU);
        c.setMotifStatut("Impayés répétés");

        service.reactiver(30L, 3L);

        assertEquals(StatutContrat.ACTIF, c.getStatut());
        assertNull(c.getMotifStatut());
        verifyNoInteractions(paiementService);
    }

    @Test
    void resilierUnContratActifAnnuleLesEcheancesEnAttente() {
        Contrat c = contratAuStatut(StatutContrat.ACTIF);

        service.resilier(30L, 3L, "Demande du client");

        assertEquals(StatutContrat.RESILIE, c.getStatut());
        assertEquals("Demande du client", c.getMotifStatut());
        verify(paiementService).annulerEcheancesEnAttente(c);
    }

    @Test
    void resilierUnContratSuspenduAnnuleLesEcheancesEnAttente() {
        Contrat c = contratAuStatut(StatutContrat.SUSPENDU);

        service.resilier(30L, 3L, "Demande du client");

        assertEquals(StatutContrat.RESILIE, c.getStatut());
        verify(paiementService).annulerEcheancesEnAttente(c);
    }

    @Test
    void onNePeutPasActiverUnContratResilie() {
        Contrat c = contratAuStatut(StatutContrat.RESILIE);
        transitionRefusee(c, () -> service.activer(30L, 3L), "Transition impossible : RESILIE → ACTIF.");
    }

    @Test
    void onNePeutPasSuspendreUneDemandeEnAttente() {
        Contrat c = contratAuStatut(StatutContrat.EN_ATTENTE);
        transitionRefusee(c, () -> service.suspendre(30L, 3L, MOTIF), "Transition impossible : EN_ATTENTE → SUSPENDU.");
    }

    @Test
    void onNePeutPasReactiverUnContratActif() {
        Contrat c = contratAuStatut(StatutContrat.ACTIF);
        transitionRefusee(c, () -> service.reactiver(30L, 3L), "Transition impossible : ACTIF → ACTIF.");
    }

    @Test
    void onNePeutPasResilierUnContratExpire() {
        Contrat c = contratAuStatut(StatutContrat.EXPIRE);
        transitionRefusee(c, () -> service.resilier(30L, 3L, MOTIF), "Transition impossible : EXPIRE → RESILIE.");
    }

    @Test
    void onNePeutPasRefuserUnContratActif() {
        Contrat c = contratAuStatut(StatutContrat.ACTIF);
        transitionRefusee(c, () -> service.refuser(30L, 3L, MOTIF), "Transition impossible : ACTIF → RESILIE.");
    }

    @Test
    void validerUnContratSuspenduPasseParReactiverEtNeRegenerePasLesEcheances() {
        Contrat c = contratAuStatut(StatutContrat.SUSPENDU);
        transitionRefusee(c, () -> service.activer(30L, 3L), "Transition impossible : SUSPENDU → ACTIF.");
    }

    @Test
    void unContratResilieNePeutPlusChanger() {
        Contrat c = contratAuStatut(StatutContrat.RESILIE);
        transitionRefusee(c, () -> service.suspendre(30L, 3L, MOTIF), "Transition impossible : RESILIE → SUSPENDU.");
        transitionRefusee(c, () -> service.reactiver(30L, 3L), "Transition impossible : RESILIE → ACTIF.");
    }

    @Test
    void leMotifEstObligatoire() {
        Contrat c = contratAuStatut(StatutContrat.ACTIF);
        transitionRefusee(c, () -> service.suspendre(30L, 3L, null), ContratService.MOTIF_OBLIGATOIRE);
        transitionRefusee(c, () -> service.suspendre(30L, 3L, ""), ContratService.MOTIF_OBLIGATOIRE);
        transitionRefusee(c, () -> service.resilier(30L, 3L, "  abc  "), ContratService.MOTIF_OBLIGATOIRE);
    }

    @Test
    void leMotifFaitAuPlus500Caracteres() {
        Contrat c = contratAuStatut(StatutContrat.ACTIF);
        transitionRefusee(c, () -> service.suspendre(30L, 3L, "x".repeat(501)), ContratService.MOTIF_TROP_LONG);

        service.suspendre(30L, 3L, "x".repeat(500));
        assertEquals(StatutContrat.SUSPENDU, c.getStatut());
    }

    @Test
    void leMotifEstVerifieAvantLaDemandeDeRefus() {
        Contrat c = contratAuStatut(StatutContrat.EN_ATTENTE);
        transitionRefusee(c, () -> service.refuser(30L, 3L, "non"), ContratService.MOTIF_OBLIGATOIRE);
    }

    @Test
    void unContratInexistantEstRefuse() {
        when(contratDao.findById(404L)).thenReturn(Optional.empty());
        RegleMetierException erreur = assertThrows(RegleMetierException.class, () -> service.activer(404L, 3L));
        assertEquals(ContratService.CONTRAT_INTROUVABLE, erreur.getMessage());
    }

    // --- Modification (#60) -----------------------------------------------------------

    /** Contrat 40 du client 5 : assurance auto, garantie vol, 350 € par an, mensuel. */
    private Contrat contratModifiable(StatutContrat statut) {
        Contrat c = new Contrat();
        c.setId(40L);
        c.setClient(client);
        c.setStatut(statut);
        c.setTypeAssurance(auto);
        c.getGaranties().add(vol);
        c.setDateDebut(DEBUT);
        c.setDateFin(DEBUT.plusYears(1).minusDays(1));
        c.setFrequencePaiement(FrequencePaiement.MENSUELLE);
        c.setPrime(new BigDecimal("350.00"));
        when(contratDao.findById(40L)).thenReturn(Optional.of(c));
        return c;
    }

    /** Second type d'assurance (id 2), qui propose la garantie 12. */
    private TypeAssurance habitation() {
        TypeAssurance habitation = type(2L, "200");
        habitation.getGarantiesDisponibles().add(garantieAutreType);
        when(typeAssuranceDao.findAvecGaranties(2L)).thenReturn(Optional.of(habitation));
        return habitation;
    }

    private static ContratDemande modification(Long typeId, Set<Long> garanties, LocalDate debut,
                                               LocalDate fin, FrequencePaiement frequence) {
        return new ContratDemande(5L, typeId, garanties, debut, fin, frequence);
    }

    @Test
    void unContratEnAttenteEstEntierementModifiable() {
        Contrat c = contratModifiable(StatutContrat.EN_ATTENTE);
        TypeAssurance habitation = habitation();
        LocalDate debut = DEBUT.plusMonths(1);

        service.modifier(40L, modification(2L, Set.of(12L), debut, debut.plusMonths(6),
                FrequencePaiement.TRIMESTRIELLE), 3L);

        assertSame(habitation, c.getTypeAssurance());
        assertEquals(Set.of(garantieAutreType), c.getGaranties());
        assertEquals(debut, c.getDateDebut());
        assertEquals(debut.plusMonths(6), c.getDateFin());
        assertEquals(FrequencePaiement.TRIMESTRIELLE, c.getFrequencePaiement());
        assertEquals(new BigDecimal("280.00"), c.getPrime());
        assertSame(client, c.getClient());
        verify(contratDao).save(c);
        verifyNoInteractions(paiementService);
    }

    @Test
    void ajouterUneGarantieSurUnContratActifRecalculeLaPrimeEtLesEcheances() {
        Contrat c = contratModifiable(StatutContrat.ACTIF);

        service.modifier(40L, modification(null, Set.of(10L, 11L), null, null, null), 3L);

        assertEquals(Set.of(vol, incendie), c.getGaranties());
        assertEquals(new BigDecimal("375.50"), c.getPrime());
        verify(paiementService).regenererEcheances(c);
        verify(contratDao).save(c);
    }

    @Test
    void surUnContratActifLesValeursInchangeesEnvoyeesSontAcceptees() {
        Contrat c = contratModifiable(StatutContrat.ACTIF);

        service.modifier(40L, modification(1L, Set.of(10L, 11L), c.getDateDebut(), c.getDateFin(),
                FrequencePaiement.MENSUELLE), 3L);

        assertEquals(new BigDecimal("375.50"), c.getPrime());
    }

    /** La modification est refusée avec ce message et le contrat ne change pas. */
    private void modificationRefusee(Contrat c, ContratDemande d, String message) {
        BigDecimal prime = c.getPrime();
        LocalDate debut = c.getDateDebut();
        Set<Garantie> garanties = Set.copyOf(c.getGaranties());
        RegleMetierException erreur = assertThrows(RegleMetierException.class, () -> service.modifier(40L, d, 3L));
        assertEquals(message, erreur.getMessage());
        assertEquals(prime, c.getPrime());
        assertEquals(debut, c.getDateDebut());
        assertEquals(garanties, Set.copyOf(c.getGaranties()));
        verify(contratDao, never()).save(any());
        verifyNoInteractions(paiementService);
    }

    @Test
    void changerLesDatesDUnContratActifEstRefuseMemeSiEnvoye() {
        Contrat c = contratModifiable(StatutContrat.ACTIF);
        modificationRefusee(c, modification(null, Set.of(10L, 11L), DEBUT.plusDays(3), null, null),
                ContratService.SEULES_GARANTIES);
        modificationRefusee(c, modification(null, Set.of(10L, 11L), null, DEBUT.plusMonths(3), null),
                ContratService.SEULES_GARANTIES);
    }

    @Test
    void changerLeTypeOuLaFrequenceDUnContratActifEstRefuse() {
        Contrat c = contratModifiable(StatutContrat.ACTIF);
        habitation();
        modificationRefusee(c, modification(2L, Set.of(12L), null, null, null), ContratService.SEULES_GARANTIES);
        modificationRefusee(c, modification(null, Set.of(10L), null, null, FrequencePaiement.ANNUELLE),
                ContratService.SEULES_GARANTIES);
    }

    @Test
    void uneGarantieDUnAutreTypeEstRefuseeSurUnContratActif() {
        Contrat c = contratModifiable(StatutContrat.ACTIF);
        modificationRefusee(c, modification(null, Set.of(10L, 12L), null, null, null),
                ContratService.GARANTIE_INDISPONIBLE);
    }

    @Test
    void unContratSuspenduResilieOuExpireNePeutPlusEtreModifie() {
        for (StatutContrat statut : new StatutContrat[] {
                StatutContrat.SUSPENDU, StatutContrat.RESILIE, StatutContrat.EXPIRE}) {
            Contrat c = contratModifiable(statut);
            modificationRefusee(c, modification(1L, Set.of(10L, 11L), DEBUT, null, FrequencePaiement.MENSUELLE),
                    "Ce contrat ne peut plus être modifié.");
        }
    }

    @Test
    void uneModificationEnAttenteAvecDatesIncoherentesEstRefusee() {
        Contrat c = contratModifiable(StatutContrat.EN_ATTENTE);
        modificationRefusee(c, modification(1L, Set.of(10L), DEBUT, DEBUT, FrequencePaiement.MENSUELLE),
                ContratService.DATE_FIN_AVANT_DEBUT);
    }

    // --- Renouvellement (#61) -------------------------------------------------------

    private static final LocalDate AUJOURDHUI = LocalDate.of(2026, 11, 21);

    /** Contrat 50 du client 5 : auto, vol + incendie, mensuel, au statut et à la date de fin donnés. */
    private Contrat contratARenouveler(StatutContrat statut, LocalDate fin) {
        Contrat c = new Contrat();
        c.setId(50L);
        c.setNumero("CTR-2025-000050");
        c.setClient(client);
        c.setStatut(statut);
        c.setTypeAssurance(auto);
        c.getGaranties().addAll(Set.of(vol, incendie));
        c.setDateDebut(fin.minusYears(1).plusDays(1));
        c.setDateFin(fin);
        c.setFrequencePaiement(FrequencePaiement.TRIMESTRIELLE);
        c.setPrime(new BigDecimal("300.00"));
        when(contratDao.findById(50L)).thenReturn(Optional.of(c));
        when(contratDao.findRenouvellement(50L)).thenReturn(Optional.empty());
        return c;
    }

    @Test
    void renouvelerUnContratActifCreeUnContratEnAttenteLieALAncien() {
        Contrat ancien = contratARenouveler(StatutContrat.ACTIF, AUJOURDHUI.plusDays(30));
        Utilisateur agent = agent3();

        Contrat nouveau = service.renouveler(50L, 3L, AUJOURDHUI);

        assertEquals("CTR-2026-000001", nouveau.getNumero());
        assertEquals(StatutContrat.EN_ATTENTE, nouveau.getStatut());
        assertSame(ancien, nouveau.getContratOrigine());
        assertSame(client, nouveau.getClient());
        assertSame(auto, nouveau.getTypeAssurance());
        assertEquals(Set.of(vol, incendie), nouveau.getGaranties());
        assertEquals(new BigDecimal("375.50"), nouveau.getPrime());
        assertEquals(FrequencePaiement.TRIMESTRIELLE, nouveau.getFrequencePaiement());
        assertSame(agent, nouveau.getAgent());
        assertEquals(AUJOURDHUI.plusDays(31), nouveau.getDateDebut());
        assertEquals(AUJOURDHUI.plusDays(31).plusYears(1).minusDays(1), nouveau.getDateFin());
        assertEquals(StatutContrat.ACTIF, ancien.getStatut());
        verify(contratDao).save(nouveau);
    }

    @Test
    void unContratActifAExactement60JoursDeSaFinEstRenouvelable() {
        contratARenouveler(StatutContrat.ACTIF, AUJOURDHUI.plusDays(60));
        assertEquals(StatutContrat.EN_ATTENTE, service.renouveler(50L, null, AUJOURDHUI).getStatut());
    }

    @Test
    void unContratExpireRecommenceAujourdhui() {
        contratARenouveler(StatutContrat.EXPIRE, AUJOURDHUI.minusMonths(2));

        Contrat nouveau = service.renouveler(50L, null, AUJOURDHUI);

        assertEquals(AUJOURDHUI, nouveau.getDateDebut());
        assertEquals(AUJOURDHUI.plusYears(1).minusDays(1), nouveau.getDateFin());
    }

    @Test
    void lesGarantiesInactivesOuPlusDisponiblesNeSontPasReprises() {
        contratARenouveler(StatutContrat.ACTIF, AUJOURDHUI.plusDays(10));
        incendie.setActif(false);

        Contrat nouveau = service.renouveler(50L, null, AUJOURDHUI);

        assertEquals(Set.of(vol), nouveau.getGaranties());
        assertEquals(new BigDecimal("350.00"), nouveau.getPrime());

        auto.getGarantiesDisponibles().remove(vol);
        incendie.setActif(true);
        when(contratDao.findRenouvellement(50L)).thenReturn(Optional.empty());
        assertEquals(Set.of(incendie), service.renouveler(50L, null, AUJOURDHUI).getGaranties());
    }

    /** Le renouvellement est refusé avec ce message et aucun contrat n'est créé. */
    private void renouvellementRefuse(String message) {
        RegleMetierException erreur = assertThrows(RegleMetierException.class,
                () -> service.renouveler(50L, 3L, AUJOURDHUI));
        assertEquals(message, erreur.getMessage());
        verify(contratDao, never()).save(any());
    }

    @Test
    void unContratActifAPlusDe60JoursDeSaFinNEstPasRenouvelable() {
        contratARenouveler(StatutContrat.ACTIF, AUJOURDHUI.plusDays(61));
        renouvellementRefuse(ContratService.RENOUVELLEMENT_TROP_TOT);
    }

    @Test
    void unStatutNonEligibleNEstPasRenouvelable() {
        for (StatutContrat statut : new StatutContrat[] {
                StatutContrat.EN_ATTENTE, StatutContrat.SUSPENDU, StatutContrat.RESILIE}) {
            contratARenouveler(statut, AUJOURDHUI.plusDays(10));
            renouvellementRefuse(ContratService.STATUT_NON_RENOUVELABLE);
        }
    }

    @Test
    void unContratDejaRenouveleNePeutPasLEtreUneSecondeFois() {
        contratARenouveler(StatutContrat.ACTIF, AUJOURDHUI.plusDays(10));
        when(contratDao.findRenouvellement(50L)).thenReturn(Optional.of(new Contrat()));
        renouvellementRefuse("Ce contrat a déjà été renouvelé.");
    }

    @Test
    void sansAucuneGarantieEncoreDisponibleLeRenouvellementEstRefuse() {
        contratARenouveler(StatutContrat.EXPIRE, AUJOURDHUI.minusDays(5));
        vol.setActif(false);
        incendie.setActif(false);
        renouvellementRefuse(ContratService.AUCUNE_GARANTIE_DISPONIBLE);
    }

    @Test
    void leBoutonRenouvelerSuitLesMemesRegles() {
        Contrat actifProche = contratARenouveler(StatutContrat.ACTIF, AUJOURDHUI.plusDays(30));
        assertTrue(service.peutEtreRenouvele(actifProche, false, AUJOURDHUI));
        assertFalse(service.peutEtreRenouvele(actifProche, true, AUJOURDHUI));

        assertTrue(service.peutEtreRenouvele(contratARenouveler(StatutContrat.EXPIRE, AUJOURDHUI.minusDays(1)),
                false, AUJOURDHUI));
        assertFalse(service.peutEtreRenouvele(contratARenouveler(StatutContrat.ACTIF, AUJOURDHUI.plusDays(90)),
                false, AUJOURDHUI));
        assertFalse(service.peutEtreRenouvele(contratARenouveler(StatutContrat.SUSPENDU, AUJOURDHUI.plusDays(5)),
                false, AUJOURDHUI));
    }

    // --- Expiration automatique (#62) -------------------------------------------------

    private static Contrat contratEchu(long id, StatutContrat statut, LocalDate fin) {
        Contrat c = new Contrat();
        c.setId(id);
        c.setStatut(statut);
        c.setDateFin(fin);
        return c;
    }

    @Test
    void lesContratsActifsEtSuspendusEchusExpirent() {
        Contrat actif = contratEchu(61L, StatutContrat.ACTIF, AUJOURDHUI.minusDays(1));
        Contrat suspendu = contratEchu(62L, StatutContrat.SUSPENDU, AUJOURDHUI.minusMonths(3));
        when(contratDao.findEchus(AUJOURDHUI)).thenReturn(List.of(actif, suspendu));

        assertEquals(2, service.expirerContratsEchus(AUJOURDHUI));

        assertEquals(StatutContrat.EXPIRE, actif.getStatut());
        assertEquals(StatutContrat.EXPIRE, suspendu.getStatut());
        verify(paiementService).annulerEcheancesApres(actif, actif.getDateFin());
        verify(paiementService).annulerEcheancesApres(suspendu, suspendu.getDateFin());
        verify(contratDao).save(actif);
        verify(contratDao).save(suspendu);
        verify(tx).commit();
    }

    @Test
    void lesContratsEnAttenteOuNonEchusNeChangentPas() {
        Contrat enAttente = contratEchu(63L, StatutContrat.EN_ATTENTE, AUJOURDHUI.minusDays(5));
        Contrat finitAujourdhui = contratEchu(64L, StatutContrat.ACTIF, AUJOURDHUI);
        Contrat futur = contratEchu(65L, StatutContrat.ACTIF, AUJOURDHUI.plusMonths(2));
        when(contratDao.findEchus(AUJOURDHUI)).thenReturn(List.of(enAttente, finitAujourdhui, futur));

        assertEquals(0, service.expirerContratsEchus(AUJOURDHUI));

        assertEquals(StatutContrat.EN_ATTENTE, enAttente.getStatut());
        assertEquals(StatutContrat.ACTIF, finitAujourdhui.getStatut());
        assertEquals(StatutContrat.ACTIF, futur.getStatut());
        verify(contratDao, never()).save(any());
        verifyNoInteractions(paiementService);
    }

    @Test
    void sansContratEchuRienNEstFait() {
        when(contratDao.findEchus(AUJOURDHUI)).thenReturn(List.of());
        assertEquals(0, service.expirerContratsEchus(AUJOURDHUI));
        verify(contratDao, never()).save(any());
    }
}
