package com.assurflow.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.assurflow.dao.PaiementDao;
import com.assurflow.model.Contrat;
import com.assurflow.model.FrequencePaiement;
import com.assurflow.model.ModePaiement;
import com.assurflow.model.Paiement;
import com.assurflow.model.StatutPaiement;
import com.assurflow.util.JpaUtil;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityTransaction;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class PaiementServiceTest {

    private static final LocalDate DEBUT = LocalDate.of(2026, 12, 1);

    private final PaiementDao paiementDao = mock(PaiementDao.class);
    private final PaiementService service = new PaiementService(paiementDao);
    /** Échéances déjà enregistrées pour le contrat 7. */
    private final List<Paiement> existantes = new ArrayList<>();

    @BeforeEach
    void preparer() {
        EntityManager em = mock(EntityManager.class);
        when(em.getTransaction()).thenReturn(mock(EntityTransaction.class));
        JpaUtil.bind(em);

        AtomicInteger compteur = new AtomicInteger();
        when(paiementDao.nextReference()).thenAnswer(appel -> "PAY-2026-%06d".formatted(compteur.incrementAndGet()));
        when(paiementDao.save(any())).thenAnswer(appel -> appel.getArgument(0));
        when(paiementDao.findByContrat(7L)).thenReturn(existantes);
        when(paiementDao.findByContratPourModification(7L)).thenReturn(existantes);
    }

    @AfterEach
    void delier() {
        JpaUtil.unbind();
    }

    private static Contrat contrat(String prime, FrequencePaiement frequence, LocalDate debut) {
        Contrat c = new Contrat();
        c.setId(7L);
        c.setPrime(new BigDecimal(prime));
        c.setFrequencePaiement(frequence);
        c.setDateDebut(debut);
        c.setDateFin(debut.plusYears(1).minusDays(1));
        return c;
    }

    private static Paiement echeance(String montant, StatutPaiement statut, LocalDate date) {
        Paiement p = new Paiement();
        p.setMontant(new BigDecimal(montant));
        p.setStatut(statut);
        p.setDateEcheance(date);
        if (statut == StatutPaiement.PAYE) {
            p.setDatePaiement(date);
            p.setModePaiement(ModePaiement.CARTE);
        }
        return p;
    }

    private static BigDecimal somme(List<Paiement> echeances) {
        BigDecimal total = BigDecimal.ZERO;
        for (Paiement p : echeances) {
            total = total.add(p.getMontant());
        }
        return total;
    }

    private static List<BigDecimal> montants(List<Paiement> echeances) {
        return echeances.stream().map(Paiement::getMontant).toList();
    }

    @Test
    void resumeCalculeLesTotauxEtClasseLesPaiements() {
        LocalDate aujourdhui = LocalDate.of(2026, 1, 15);
        Paiement payeCetteAnnee = echeance("19.00", StatutPaiement.PAYE, aujourdhui.minusMonths(1));
        payeCetteAnnee.setDatePaiement(aujourdhui.minusDays(9));
        Paiement payeAnneePrecedente = echeance("20.00", StatutPaiement.PAYE, aujourdhui.minusDays(10));
        payeAnneePrecedente.setDatePaiement(aujourdhui.minusYears(1));
        Paiement enRetard = echeance("30.00", StatutPaiement.EN_ATTENTE, aujourdhui.minusDays(1));
        Paiement pourAujourdhui = echeance("40.00", StatutPaiement.EN_ATTENTE, aujourdhui);
        Paiement aVenir = echeance("50.00", StatutPaiement.EN_ATTENTE, aujourdhui.plusDays(1));
        Paiement annule = echeance("60.00", StatutPaiement.ANNULE, aujourdhui.plusDays(2));
        when(paiementDao.findByClient(12L)).thenReturn(
                List.of(payeCetteAnnee, payeAnneePrecedente, enRetard, pourAujourdhui, aVenir, annule));

        PaiementService.ResumeClient resume = service.resumeClient(12L, null, aujourdhui);

        assertEquals(new BigDecimal("19.00"), resume.totalPayeAnnee());
        assertEquals(new BigDecimal("120.00"), resume.montantEnAttente());
        assertEquals(aujourdhui, resume.prochaineEcheance());
        assertEquals(1, resume.nombreEnRetard());
        assertEquals(List.of(pourAujourdhui, aVenir), resume.prochainesEcheances());
        assertEquals(List.of(enRetard), resume.enRetard());
        assertEquals(List.of(payeCetteAnnee, payeAnneePrecedente), resume.payes());
        assertEquals(List.of(annule, aVenir, pourAujourdhui, enRetard, payeAnneePrecedente, payeCetteAnnee),
                resume.historique());
    }

    @Test
    void resumeConserveUnPaiementSansDateSansLeCompterDansLeTotalAnnuel() {
        LocalDate aujourdhui = LocalDate.of(2026, 1, 15);
        Paiement sansDate = echeance("19.00", StatutPaiement.PAYE, aujourdhui.minusDays(2));
        sansDate.setDatePaiement(null);
        Paiement dateRenseignee = echeance("27.00", StatutPaiement.PAYE, aujourdhui.minusDays(1));
        when(paiementDao.findByClient(12L)).thenReturn(List.of(sansDate, dateRenseignee));

        PaiementService.ResumeClient resume = service.resumeClient(12L, null, aujourdhui);

        assertEquals(new BigDecimal("27.00"), resume.totalPayeAnnee());
        assertEquals(List.of(dateRenseignee, sansDate), resume.payes());
        assertEquals(List.of(dateRenseignee, sansDate), resume.historique());
    }

    @Test
    void filtreLeResumeParContratParmiLesPaiementsDuClient() {
        Paiement selectionne = echeance("30.00", StatutPaiement.EN_ATTENTE, DEBUT);
        selectionne.setContrat(contrat("30.00", FrequencePaiement.ANNUELLE, DEBUT));
        Paiement autre = echeance("70.00", StatutPaiement.EN_ATTENTE, DEBUT.plusDays(1));
        Contrat autreContrat = contrat("70.00", FrequencePaiement.ANNUELLE, DEBUT);
        autreContrat.setId(8L);
        autre.setContrat(autreContrat);
        when(paiementDao.findByClient(12L)).thenReturn(List.of(selectionne, autre));

        PaiementService.ResumeClient resume = service.resumeClient(12L, 7L, DEBUT);

        assertEquals(List.of(selectionne), resume.historique());
        assertEquals(List.of(selectionne), resume.prochainesEcheances());
        assertEquals(new BigDecimal("30.00"), resume.montantEnAttente());
    }

    @Test
    void resumeSansPaiement() {
        when(paiementDao.findByClient(12L)).thenReturn(List.of());

        PaiementService.ResumeClient resume = service.resumeClient(12L);

        assertEquals(BigDecimal.ZERO, resume.totalPayeAnnee());
        assertEquals(BigDecimal.ZERO, resume.montantEnAttente());
        assertNull(resume.prochaineEcheance());
        assertEquals(0, resume.nombreEnRetard());
        assertTrue(resume.historique().isEmpty());
    }

    @Test
    void mensuelleDe1000Euros() {
        List<Paiement> echeances = service.genererEcheances(contrat("1000.00", FrequencePaiement.MENSUELLE, DEBUT));

        assertEquals(12, echeances.size());
        for (int i = 0; i < 11; i++) {
            assertEquals(new BigDecimal("83.33"), echeances.get(i).getMontant());
        }
        assertEquals(new BigDecimal("83.37"), echeances.get(11).getMontant());
        assertEquals(new BigDecimal("1000.00"), somme(echeances));
    }

    @Test
    void trimestrielleDe1000Euros() {
        List<Paiement> echeances = service.genererEcheances(contrat("1000.00", FrequencePaiement.TRIMESTRIELLE, DEBUT));

        assertEquals(List.of(new BigDecimal("250.00"), new BigDecimal("250.00"),
                new BigDecimal("250.00"), new BigDecimal("250.00")), montants(echeances));
        assertEquals(new BigDecimal("1000.00"), somme(echeances));
    }

    @Test
    void annuelleDe1000Euros() {
        List<Paiement> echeances = service.genererEcheances(contrat("1000.00", FrequencePaiement.ANNUELLE, DEBUT));

        assertEquals(List.of(new BigDecimal("1000.00")), montants(echeances));
        assertEquals(DEBUT, echeances.get(0).getDateEcheance());
    }

    @Test
    void lesDatesMensuellesCommencentADateDebutPuisTousLesMois() {
        List<Paiement> echeances = service.genererEcheances(contrat("1000.00", FrequencePaiement.MENSUELLE, DEBUT));

        for (int i = 0; i < 12; i++) {
            assertEquals(DEBUT.plusMonths(i), echeances.get(i).getDateEcheance());
        }
    }

    @Test
    void lesDatesTrimestriellesSontTousLesTroisMois() {
        List<Paiement> echeances = service.genererEcheances(contrat("1000.00", FrequencePaiement.TRIMESTRIELLE, DEBUT));

        assertEquals(List.of(DEBUT, DEBUT.plusMonths(3), DEBUT.plusMonths(6), DEBUT.plusMonths(9)),
                echeances.stream().map(Paiement::getDateEcheance).toList());
    }

    @Test
    void unContratCommenceLe31GardeLaFinDuMois() {
        List<Paiement> echeances = service.genererEcheances(
                contrat("1200.00", FrequencePaiement.MENSUELLE, LocalDate.of(2027, 1, 31)));

        assertEquals(LocalDate.of(2027, 2, 28), echeances.get(1).getDateEcheance());
        assertEquals(LocalDate.of(2027, 3, 31), echeances.get(2).getDateEcheance());
    }

    @Test
    void lesEcheancesSontEnAttenteRattacheesAuContratAvecUneReference() {
        Contrat c = contrat("1000.00", FrequencePaiement.TRIMESTRIELLE, DEBUT);
        List<Paiement> echeances = service.genererEcheances(c);

        for (Paiement p : echeances) {
            assertEquals(StatutPaiement.EN_ATTENTE, p.getStatut());
            assertEquals(c, p.getContrat());
        }
        assertEquals("PAY-2026-000001", echeances.get(0).getReference());
        assertEquals("PAY-2026-000004", echeances.get(3).getReference());
    }

    @ParameterizedTest
    @CsvSource({
            "1000.00, MENSUELLE", "375.50, MENSUELLE", "999.99, MENSUELLE", "12.11, MENSUELLE",
            "375.50, TRIMESTRIELLE", "100.01, TRIMESTRIELLE", "0.07, TRIMESTRIELLE",
            "375.50, ANNUELLE", "0.05, MENSUELLE"
    })
    void laSommeDesEcheancesVautToujoursLaPrime(String prime, FrequencePaiement frequence) {
        List<Paiement> echeances = service.genererEcheances(contrat(prime, frequence, DEBUT));

        assertEquals(new BigDecimal(prime), somme(echeances));
        for (Paiement p : echeances) {
            assertTrue(p.getMontant().signum() > 0, "aucune échéance à 0 € (contrainte de la table)");
        }
    }

    @Test
    void uneEcheanceQuiVaudraitZeroNEstPasCreee() {
        List<Paiement> echeances = service.genererEcheances(contrat("0.05", FrequencePaiement.MENSUELLE, DEBUT));

        assertEquals(List.of(new BigDecimal("0.05")), montants(echeances));
        assertEquals(DEBUT.plusMonths(11), echeances.get(0).getDateEcheance());
    }

    @Test
    void unePrimeNulleNeCreeAucuneEcheance() {
        assertTrue(service.genererEcheances(contrat("0.00", FrequencePaiement.MENSUELLE, DEBUT)).isEmpty());
        verify(paiementDao, never()).save(any());
    }

    @Test
    void rienNEstCreeSiLeContratADejaDesEcheancesEnAttente() {
        existantes.add(echeance("83.33", StatutPaiement.EN_ATTENTE, DEBUT));

        assertTrue(service.genererEcheances(contrat("1000.00", FrequencePaiement.MENSUELLE, DEBUT)).isEmpty());
        verify(paiementDao, never()).save(any());
    }

    @Test
    void regenererRecreeLeRestantDuAuxDatesAVenir() {
        // Prime passée de 1 000 € à 1 200 € ; 2 échéances de 83,33 € déjà payées.
        Contrat c = contrat("1200.00", FrequencePaiement.MENSUELLE, DEBUT);
        Paiement payee1 = echeance("83.33", StatutPaiement.PAYE, DEBUT);
        Paiement payee2 = echeance("83.33", StatutPaiement.PAYE, DEBUT.plusMonths(1));
        Paiement enAttente = echeance("83.33", StatutPaiement.EN_ATTENTE, DEBUT.plusMonths(2));
        existantes.addAll(List.of(payee1, payee2, enAttente));

        List<Paiement> recreees = service.regenererEcheances(c, DEBUT.plusMonths(1).plusDays(10));
        verify(paiementDao).findByContratPourModification(7L);

        verify(paiementDao).delete(enAttente);
        verify(paiementDao, never()).delete(payee1);
        assertEquals(10, recreees.size());
        assertEquals(DEBUT.plusMonths(2), recreees.get(0).getDateEcheance());
        assertEquals(DEBUT.plusMonths(11), recreees.get(9).getDateEcheance());
        assertEquals(new BigDecimal("1033.34"), somme(recreees));
    }

    @Test
    void regenererNeCreeRienSiToutEstPaye() {
        existantes.add(echeance("1000.00", StatutPaiement.PAYE, DEBUT));

        assertTrue(service.regenererEcheances(contrat("1000.00", FrequencePaiement.ANNUELLE, DEBUT),
                DEBUT.plusMonths(2)).isEmpty());
    }

    @Test
    void regenererSansDateAVenirCreeUneEcheanceAujourdhui() {
        LocalDate aujourdhui = DEBUT.plusMonths(3);
        existantes.add(echeance("1000.00", StatutPaiement.EN_ATTENTE, DEBUT));

        List<Paiement> recreees = service.regenererEcheances(
                contrat("1100.00", FrequencePaiement.ANNUELLE, DEBUT), aujourdhui);

        assertEquals(1, recreees.size());
        assertEquals(aujourdhui, recreees.get(0).getDateEcheance());
        assertEquals(new BigDecimal("1100.00"), recreees.get(0).getMontant());
    }

    @Test
    void annulerPasseLesEcheancesEnAttenteEnAnnule() {
        Paiement payee = echeance("250.00", StatutPaiement.PAYE, DEBUT);
        Paiement enAttente1 = echeance("250.00", StatutPaiement.EN_ATTENTE, DEBUT.plusMonths(3));
        Paiement enAttente2 = echeance("250.00", StatutPaiement.EN_ATTENTE, DEBUT.plusMonths(6));
        existantes.addAll(List.of(payee, enAttente1, enAttente2));

        service.annulerEcheancesEnAttente(contrat("1000.00", FrequencePaiement.TRIMESTRIELLE, DEBUT));
        verify(paiementDao).findByContratPourModification(7L);

        assertEquals(StatutPaiement.PAYE, payee.getStatut());
        assertEquals(StatutPaiement.ANNULE, enAttente1.getStatut());
        assertEquals(StatutPaiement.ANNULE, enAttente2.getStatut());
    }

    @Test
    void repartirMetLeResteSurLaDerniere() {
        assertEquals(List.of(new BigDecimal("0.33"), new BigDecimal("0.33"), new BigDecimal("0.34")),
                PaiementService.repartir(new BigDecimal("1.00"), 3));
    }

    @Test
    void enregistrerRenseigneLeReglementDUneEcheanceEnAttente() {
        Paiement paiement = echeance("83.33", StatutPaiement.EN_ATTENTE, DEBUT);
        when(paiementDao.findPourEnregistrement(3L)).thenReturn(Optional.of(paiement));
        LocalDate datePaiement = LocalDate.now().minusDays(1);

        service.enregistrer(3L, datePaiement, ModePaiement.VIREMENT);

        assertEquals(StatutPaiement.PAYE, paiement.getStatut());
        assertEquals(datePaiement, paiement.getDatePaiement());
        assertEquals(ModePaiement.VIREMENT, paiement.getModePaiement());
        assertEquals(new BigDecimal("83.33"), paiement.getMontant());
        assertEquals(DEBUT, paiement.getDateEcheance());
    }

    @ParameterizedTest
    @EnumSource(value = StatutPaiement.class, names = {"PAYE", "ANNULE"})
    void enregistrerRefuseUneEcheanceDejaPayeeOuAnnulee(StatutPaiement statut) {
        Paiement paiement = echeance("83.33", statut, DEBUT);
        LocalDate dateInitiale = paiement.getDatePaiement();
        ModePaiement modeInitial = paiement.getModePaiement();
        when(paiementDao.findPourEnregistrement(3L)).thenReturn(Optional.of(paiement));

        RegleMetierException erreur = assertThrows(RegleMetierException.class,
                () -> service.enregistrer(3L, LocalDate.now(), ModePaiement.CHEQUE));

        assertEquals("Cette échéance n'est pas en attente.", erreur.getMessage());
        assertEquals(statut, paiement.getStatut());
        assertEquals(dateInitiale, paiement.getDatePaiement());
        assertEquals(modeInitial, paiement.getModePaiement());
    }

    @Test
    void enregistrerRefuseUneDateFuture() {
        RegleMetierException erreur = assertThrows(RegleMetierException.class,
                () -> service.enregistrer(3L, LocalDate.now().plusDays(1), ModePaiement.CARTE));

        assertEquals("La date de paiement ne peut pas être dans le futur.", erreur.getMessage());
        verifyNoInteractions(paiementDao);
    }

    @Test
    void enregistrerExigeUneDateEtUnMode() {
        assertThrows(RegleMetierException.class, () -> service.enregistrer(3L, null, ModePaiement.CARTE));
        assertThrows(RegleMetierException.class, () -> service.enregistrer(3L, LocalDate.now(), null));
        verifyNoInteractions(paiementDao);
    }

    @Test
    void enregistrerRefuseUneEcheanceIntrouvable() {
        when(paiementDao.findPourEnregistrement(99L)).thenReturn(Optional.empty());

        RegleMetierException erreur = assertThrows(RegleMetierException.class,
                () -> service.enregistrer(99L, LocalDate.now(), ModePaiement.CARTE));

        assertEquals("Échéance introuvable.", erreur.getMessage());
    }
}
