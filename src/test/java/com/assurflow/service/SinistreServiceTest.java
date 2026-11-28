package com.assurflow.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.assurflow.dao.CommentaireSinistreDao;
import com.assurflow.dao.ContratDao;
import com.assurflow.dao.HistoriqueStatutSinistreDao;
import com.assurflow.dao.PieceJustificativeDao;
import com.assurflow.dao.SinistreDao;
import com.assurflow.dao.UtilisateurDao;
import com.assurflow.model.Client;
import com.assurflow.model.CommentaireSinistre;
import com.assurflow.model.Contrat;
import com.assurflow.model.Garantie;
import com.assurflow.model.HistoriqueStatutSinistre;
import com.assurflow.model.PieceJustificative;
import com.assurflow.model.Role;
import com.assurflow.model.Sinistre;
import com.assurflow.model.StatutContrat;
import com.assurflow.model.StatutSinistre;
import com.assurflow.model.TypeSinistre;
import com.assurflow.model.Utilisateur;
import com.assurflow.service.dto.SinistreDemande;
import com.assurflow.util.JpaUtil;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityTransaction;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

class SinistreServiceTest {

    private static final LocalDate AUJOURDHUI = LocalDate.of(2026, 11, 19);
    private static final String DESCRIPTION = "  Choc arrière au feu rouge, pare-chocs enfoncé.  ";

    private final SinistreDao sinistreDao = mock(SinistreDao.class);
    private final ContratDao contratDao = mock(ContratDao.class);
    private final HistoriqueStatutSinistreDao historiqueDao = mock(HistoriqueStatutSinistreDao.class);
    private final UtilisateurDao utilisateurDao = mock(UtilisateurDao.class);
    private final EntityTransaction tx = mock(EntityTransaction.class);
    private final PieceJustificativeDao pieceDao = mock(PieceJustificativeDao.class);
    private final CommentaireSinistreDao commentaireDao = mock(CommentaireSinistreDao.class);
    @TempDir
    Path depot;
    private SinistreService service;

    private Utilisateur utilisateurClient;
    private Contrat contrat;
    private Utilisateur agent;
    private Sinistre sinistre;

    /** Contrat 10 du client 42, actif sur 2026, avec la garantie 5 ; agent 8. */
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

        agent = new Utilisateur();
        agent.setId(8L);
        when(utilisateurDao.findById(8L)).thenReturn(Optional.of(agent));

        service = new SinistreService(sinistreDao, contratDao, historiqueDao, utilisateurDao, pieceDao, depot,
                commentaireDao);
        sinistre = new Sinistre();
        sinistre.setId(7L);
        sinistre.setContrat(contrat);
        sinistre.setStatut(StatutSinistre.DECLARE);
        when(sinistreDao.findDetail(7L)).thenReturn(Optional.of(sinistre));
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

    // ---- traitement par l'agent ----

    /** Sinistre 7 au statut donné, sur une garantie à 2000 € de plafond et 150 € de franchise. */
    private Sinistre sinistre(StatutSinistre statut) {
        Garantie garantie = new Garantie();
        garantie.setId(5L);
        garantie.setPlafond(new BigDecimal("2000.00"));
        garantie.setFranchise(new BigDecimal("150.00"));

        Sinistre sinistre = new Sinistre();
        sinistre.setId(7L);
        sinistre.setStatut(statut);
        sinistre.setGarantie(garantie);
        when(sinistreDao.findById(7L)).thenReturn(Optional.of(sinistre));
        return sinistre;
    }

    private HistoriqueStatutSinistre ligneEnregistree() {
        ArgumentCaptor<HistoriqueStatutSinistre> ligne = ArgumentCaptor.forClass(HistoriqueStatutSinistre.class);
        verify(historiqueDao).save(ligne.capture());
        return ligne.getValue();
    }

    @Test
    void prendreEnChargePasseLeSinistreEnAnalyse() {
        Sinistre sinistre = sinistre(StatutSinistre.DECLARE);

        service.prendreEnCharge(7L, 8L);

        assertEquals(StatutSinistre.EN_ANALYSE, sinistre.getStatut());
        assertSame(agent, sinistre.getAgentTraitant());
        verify(sinistreDao).save(sinistre);
        verify(tx).commit();

        HistoriqueStatutSinistre ligne = ligneEnregistree();
        assertSame(sinistre, ligne.getSinistre());
        assertEquals(StatutSinistre.DECLARE, ligne.getAncienStatut());
        assertEquals(StatutSinistre.EN_ANALYSE, ligne.getNouveauStatut());
        assertSame(agent, ligne.getAuteur());
        assertNotNull(ligne.getDateChangement());
    }

    @Test
    void accepterRenseigneLaDateDeDecision() {
        Sinistre sinistre = sinistre(StatutSinistre.EN_ANALYSE);

        service.accepter(7L, 8L);

        assertEquals(StatutSinistre.ACCEPTE, sinistre.getStatut());
        assertNotNull(sinistre.getDateDecision());
        assertNull(sinistre.getMontantIndemnisation());
        assertEquals(StatutSinistre.ACCEPTE, ligneEnregistree().getNouveauStatut());
    }

    @Test
    void refuserEnregistreLeMotifSurLeSinistreEtDansLHistorique() {
        Sinistre sinistre = sinistre(StatutSinistre.EN_ANALYSE);

        service.refuser(7L, 8L, "  Dommage antérieur à la souscription du contrat.  ");

        assertEquals(StatutSinistre.REFUSE, sinistre.getStatut());
        assertEquals("Dommage antérieur à la souscription du contrat.", sinistre.getMotifRefus());
        assertNotNull(sinistre.getDateDecision());
        assertEquals("Dommage antérieur à la souscription du contrat.", ligneEnregistree().getCommentaire());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void unRefusSansMotifEstImpossible(String motif) {
        Sinistre sinistre = sinistre(StatutSinistre.EN_ANALYSE);

        RegleMetierException erreur = assertThrows(RegleMetierException.class,
                () -> service.refuser(7L, 8L, motif));

        assertEquals("Le motif du refus est obligatoire.", erreur.getMessage());
        assertEquals(StatutSinistre.EN_ANALYSE, sinistre.getStatut());
        verifierRienDEnregistre();
    }

    @Test
    void unMotifTropLongEstRefuse() {
        sinistre(StatutSinistre.EN_ANALYSE);

        RegleMetierException erreur = assertThrows(RegleMetierException.class,
                () -> service.refuser(7L, 8L, "x".repeat(501)));

        assertEquals("Le motif ne doit pas dépasser 500 caractères.", erreur.getMessage());
        verifierRienDEnregistre();
    }

    @Test
    void indemniserJusquAuPlafondMoinsLaFranchise() {
        Sinistre sinistre = sinistre(StatutSinistre.ACCEPTE);

        service.indemniser(7L, 8L, new BigDecimal("1850.00"));

        assertEquals(StatutSinistre.INDEMNISE, sinistre.getStatut());
        assertEquals(new BigDecimal("1850.00"), sinistre.getMontantIndemnisation());
        HistoriqueStatutSinistre ligne = ligneEnregistree();
        assertEquals(StatutSinistre.ACCEPTE, ligne.getAncienStatut());
        assertEquals("1850,00 €", ligne.getCommentaire());
    }

    @Test
    void unMontantAuDelaDuPlafondMoinsLaFranchiseEstRefuse() {
        Sinistre sinistre = sinistre(StatutSinistre.ACCEPTE);

        RegleMetierException erreur = assertThrows(RegleMetierException.class,
                () -> service.indemniser(7L, 8L, new BigDecimal("1850.01")));

        assertEquals("Le montant dépasse le plafond de la garantie moins la franchise (1850,00 €).",
                erreur.getMessage());
        assertEquals(StatutSinistre.ACCEPTE, sinistre.getStatut());
        assertNull(sinistre.getMontantIndemnisation());
        verifierRienDEnregistre();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"0", "0.00", "-25.00"})
    void unMontantAbsentNulOuNegatifEstRefuse(String montant) {
        sinistre(StatutSinistre.ACCEPTE);
        BigDecimal valeur = montant == null ? null : new BigDecimal(montant);

        RegleMetierException erreur = assertThrows(RegleMetierException.class,
                () -> service.indemniser(7L, 8L, valeur));

        assertEquals("Le montant de l'indemnisation doit être positif.", erreur.getMessage());
        verifierRienDEnregistre();
    }

    @ParameterizedTest
    @CsvSource({
            "EN_ANALYSE, prendre, EN_ANALYSE",
            "ACCEPTE, prendre, EN_ANALYSE",
            "INDEMNISE, prendre, EN_ANALYSE",
            "DECLARE, accepter, ACCEPTE",
            "REFUSE, accepter, ACCEPTE",
            "INDEMNISE, accepter, ACCEPTE",
            "DECLARE, refuser, REFUSE",
            "ACCEPTE, refuser, REFUSE",
            "REFUSE, refuser, REFUSE",
            "DECLARE, indemniser, INDEMNISE",
            "EN_ANALYSE, indemniser, INDEMNISE",
            "REFUSE, indemniser, INDEMNISE",
            "INDEMNISE, indemniser, INDEMNISE"
    })
    void lesTransitionsHorsDuTableauSontInterdites(StatutSinistre statut, String action, StatutSinistre vers) {
        Sinistre sinistre = sinistre(statut);

        RegleMetierException erreur = assertThrows(RegleMetierException.class, () -> agir(action));

        assertEquals("Transition impossible : " + statut + " → " + vers + ".", erreur.getMessage());
        assertEquals(statut, sinistre.getStatut());
        verifierRienDEnregistre();
    }

    private void agir(String action) {
        switch (action) {
            case "prendre" -> service.prendreEnCharge(7L, 8L);
            case "accepter" -> service.accepter(7L, 8L);
            case "refuser" -> service.refuser(7L, 8L, "Pièces non fournies.");
            default -> service.indemniser(7L, 8L, new BigDecimal("100.00"));
        }
    }

    @Test
    void unSinistreInexistantEstSignale() {
        RegleMetierException erreur = assertThrows(RegleMetierException.class,
                () -> service.accepter(99L, 8L));

        assertEquals("Sinistre introuvable.", erreur.getMessage());
        verifierRienDEnregistre();
    }

    @Test
    void unAgentInconnuNePeutPasPrendreLeDossier() {
        Sinistre sinistre = sinistre(StatutSinistre.DECLARE);

        RegleMetierException erreur = assertThrows(RegleMetierException.class,
                () -> service.prendreEnCharge(7L, 404L));

        assertEquals("Agent introuvable.", erreur.getMessage());
        assertNull(sinistre.getAgentTraitant());
        verifierRienDEnregistre();
    }

    @Test
    void parcoursCompletPrendreAccepterIndemniser() {
        Sinistre sinistre = sinistre(StatutSinistre.DECLARE);

        service.prendreEnCharge(7L, 8L);
        service.accepter(7L, 8L);
        service.indemniser(7L, 8L, new BigDecimal("600.00"));

        assertEquals(StatutSinistre.INDEMNISE, sinistre.getStatut());
        ArgumentCaptor<HistoriqueStatutSinistre> lignes = ArgumentCaptor.forClass(HistoriqueStatutSinistre.class);
        verify(historiqueDao, times(3)).save(lignes.capture());
        List<String> etapes = lignes.getAllValues().stream()
                .map(l -> l.getAncienStatut() + "→" + l.getNouveauStatut())
                .toList();
        assertEquals(List.of("DECLARE→EN_ANALYSE", "EN_ANALYSE→ACCEPTE", "ACCEPTE→INDEMNISE"), etapes);
    }

    // --- pièces justificatives ---

    private static final byte[] PDF = {'%', 'P', 'D', 'F', '-', '1', '.', '7', 10};
    private static final byte[] JPG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16};
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10};

    private PieceJustificative deposer(Long clientId, String nom, byte[] octets) {
        return service.ajouterPiece(clientId, 7L, nom, "application/octet-stream", octets.length,
                new ByteArrayInputStream(octets));
    }

    private void verifierRienDeDepose() throws IOException {
        verify(pieceDao, never()).save(any());
        try (var fichiers = Files.walk(depot)) {
            assertEquals(0, fichiers.filter(Files::isRegularFile).count());
        }
    }

    private static RegleMetierException refus(org.junit.jupiter.api.function.Executable e) {
        return assertThrows(RegleMetierException.class, e);
    }

    @Test
    void unPdfEstStockeSousUnNomGenere() throws IOException {
        PieceJustificative piece = deposer(42L, "constat.PDF", PDF);

        assertEquals("constat.PDF", piece.getNomOriginal());
        assertEquals("application/pdf", piece.getTypeMime());
        assertEquals(PDF.length, piece.getTaille());
        assertSame(sinistre, piece.getSinistre());
        assertTrue(piece.getCheminStockage().matches("7/[0-9a-f-]{36}\\.pdf"));
        assertEquals(List.of(PDF.length), List.of(Files.readAllBytes(service.fichierDe(piece)).length));
        verify(pieceDao).save(piece);
    }

    @Test
    void unJpgEtUnPngSontAcceptes() {
        assertEquals("image/jpeg", deposer(42L, "photo.jpeg", JPG).getTypeMime());
        assertEquals("image/png", deposer(42L, "photo.png", PNG).getTypeMime());
    }

    @Test
    void unExecutableRenommeEnPdfEstRefuse() throws IOException {
        byte[] exe = {'M', 'Z', (byte) 0x90, 0, 3, 0, 0, 0};

        assertEquals("Seuls les fichiers PDF, JPG et PNG sont acceptés.",
                refus(() -> deposer(42L, "virus.pdf", exe)).getMessage());
        verifierRienDeDepose();
    }

    @Test
    void uneExtensionRefuseeOuQuiNeCorrespondPasAuContenuEstRefusee() throws IOException {
        refus(() -> deposer(42L, "constat.exe", PDF));
        refus(() -> deposer(42L, "constat", PDF));
        refus(() -> deposer(42L, "photo.png", PDF));
        verifierRienDeDepose();
    }

    @Test
    void unFichierVideEstRefuse() throws IOException {
        assertEquals("Le fichier est vide.", refus(() -> deposer(42L, "vide.pdf", new byte[0])).getMessage());
        verifierRienDeDepose();
    }

    @Test
    void unFichierTropGrosAnnonceEstRefuse() throws IOException {
        RegleMetierException erreur = refus(() -> service.ajouterPiece(42L, 7L, "gros.pdf", "application/pdf",
                5L * 1024 * 1024 + 1, new ByteArrayInputStream(PDF)));

        assertEquals("Chaque fichier doit faire 5 Mo au maximum.", erreur.getMessage());
        verifierRienDeDepose();
    }

    @Test
    void unFichierPlusGrosQueSaTailleAnnonceeEstRefuseEtEfface() throws IOException {
        byte[] gros = new byte[5 * 1024 * 1024 + 1];
        System.arraycopy(PDF, 0, gros, 0, PDF.length);

        refus(() -> service.ajouterPiece(42L, 7L, "gros.pdf", "application/pdf", 10, new ByteArrayInputStream(gros)));
        verifierRienDeDepose();
    }

    @Test
    void laSixiemePieceEstRefusee() throws IOException {
        for (int i = 0; i < 5; i++) {
            deposer(42L, "p" + i + ".pdf", PDF);
        }

        assertEquals("Un sinistre accepte 5 pièces justificatives au maximum.",
                refus(() -> deposer(42L, "p5.pdf", PDF)).getMessage());
        try (var fichiers = Files.walk(depot)) {
            assertEquals(5, fichiers.filter(Files::isRegularFile).count());
        }
    }

    @ParameterizedTest
    @EnumSource(value = StatutSinistre.class, names = {"ACCEPTE", "REFUSE", "INDEMNISE"})
    void lesStatutsFinauxRefusentLesPieces(StatutSinistre statut) throws IOException {
        sinistre.setStatut(statut);

        refus(() -> deposer(42L, "constat.pdf", PDF));
        verifierRienDeDepose();
    }

    @Test
    void unSinistreEnAnalyseAccepteLesPieces() {
        sinistre.setStatut(StatutSinistre.EN_ANALYSE);

        assertNotNull(deposer(42L, "constat.pdf", PDF));
    }

    @Test
    void leSinistreDUnAutreClientEstRefuseCommeSIlNExistaitPas() throws IOException {
        RegleMetierException autre = refus(() -> deposer(99L, "constat.pdf", PDF));
        RegleMetierException inexistant = refus(() -> service.ajouterPiece(42L, 8L, "constat.pdf",
                "application/pdf", PDF.length, new ByteArrayInputStream(PDF)));

        assertEquals("Sinistre introuvable.", autre.getMessage());
        assertEquals(inexistant.getMessage(), autre.getMessage());
        verifierRienDeDepose();
    }

    @Test
    void leNomDOrigineEstNettoyeDeSonDossierEtDesCaracteresDeControle() {
        PieceJustificative piece = deposer(42L, "..\\..\\dossier/constat\n.pdf", PDF);

        assertEquals("constat.pdf", piece.getNomOriginal());
    }

    @Test
    void uneEcritureEnEchecNeLaisseAucunFichier() throws IOException {
        when(pieceDao.save(any())).thenThrow(new IllegalStateException("base"));

        assertThrows(IllegalStateException.class, () -> deposer(42L, "constat.pdf", PDF));
        try (var fichiers = Files.walk(depot)) {
            assertEquals(0, fichiers.filter(Files::isRegularFile).count());
        }
    }

    @Test
    void unClientNeVoitQueLesPiecesDeSesSinistres() {
        PieceJustificative piece = new PieceJustificative();
        piece.setSinistre(sinistre);
        when(pieceDao.findById(3L)).thenReturn(Optional.of(piece));

        assertTrue(service.pieceAccessible(3L, Role.CLIENT, 42L).isPresent());
        assertFalse(service.pieceAccessible(3L, Role.CLIENT, 99L).isPresent());
        assertFalse(service.pieceAccessible(3L, Role.CLIENT, null).isPresent());
        assertTrue(service.pieceAccessible(3L, Role.AGENT, null).isPresent());
        assertTrue(service.pieceAccessible(3L, Role.ADMIN, null).isPresent());
        assertFalse(service.pieceAccessible(4L, Role.ADMIN, null).isPresent());
    }

    @Test
    void unCheminHorsDuDossierDeDepotEstRefuse() {
        PieceJustificative piece = new PieceJustificative();
        piece.setCheminStockage("../secret");

        assertThrows(IllegalStateException.class, () -> service.fichierDe(piece));
    }

    // ---- commentaires de l'agent ----

    @Test
    void unCommentaireEstEnregistreAvecSonAuteurEtSaVisibilite() {
        Sinistre sinistre = sinistre(StatutSinistre.EN_ANALYSE);

        CommentaireSinistre commentaire = service.commenter(7L, 8L, "  Expertise demandée au garage.  ", true);

        assertSame(sinistre, commentaire.getSinistre());
        assertSame(agent, commentaire.getAuteur());
        assertEquals("Expertise demandée au garage.", commentaire.getContenu());
        assertTrue(commentaire.isVisibleClient());
        assertNotNull(commentaire.getDateCreation());
        verify(commentaireDao).save(commentaire);
        verify(tx).commit();
    }

    @Test
    void unCommentaireInterneResteInterne() {
        sinistre(StatutSinistre.EN_ANALYSE);

        assertFalse(service.commenter(7L, 8L, "Facture à vérifier avec l'expert.", false).isVisibleClient());
    }

    @ParameterizedTest
    @EnumSource(StatutSinistre.class)
    void onPeutCommenterQuelQueSoitLeStatut(StatutSinistre statut) {
        sinistre(statut);

        service.commenter(7L, 8L, "Note de suivi.", false);

        verify(commentaireDao).save(any());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void unCommentaireVideEstRefuse(String contenu) {
        sinistre(StatutSinistre.EN_ANALYSE);

        RegleMetierException erreur = assertThrows(RegleMetierException.class,
                () -> service.commenter(7L, 8L, contenu, true));

        assertEquals("Le commentaire ne peut pas être vide.", erreur.getMessage());
        verify(commentaireDao, never()).save(any());
    }

    @Test
    void unCommentaireDe2000CaracteresPasseMaisPas2001() {
        sinistre(StatutSinistre.EN_ANALYSE);

        service.commenter(7L, 8L, "x".repeat(2000), false);
        RegleMetierException erreur = assertThrows(RegleMetierException.class,
                () -> service.commenter(7L, 8L, "x".repeat(2001), false));

        assertEquals("Le commentaire ne doit pas dépasser 2000 caractères.", erreur.getMessage());
        verify(commentaireDao, times(1)).save(any());
    }

    @Test
    void unCommentaireSurUnSinistreInconnuEstRefuse() {
        RegleMetierException erreur = assertThrows(RegleMetierException.class,
                () -> service.commenter(99L, 8L, "Bonjour", true));

        assertEquals("Sinistre introuvable.", erreur.getMessage());
        verify(commentaireDao, never()).save(any());
    }
}
