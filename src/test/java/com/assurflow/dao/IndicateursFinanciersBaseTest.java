package com.assurflow.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.assurflow.dao.dto.PointMensuel;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Indicateurs financiers et de performance de {@link StatistiqueDao} sur une vraie base
 * PostgreSQL, avec des données connues. Même fonctionnement que {@link StatistiqueDaoBaseTest} :
 * ignoré sans {@code TEST_DB_URL}, et tout se passe dans une transaction annulée à la fin.
 */
class IndicateursFinanciersBaseTest {

    private static final LocalDate DU = LocalDate.of(2025, 12, 1);
    private static final LocalDate AU = LocalDate.of(2026, 11, 30);
    /** Une année sans aucune donnée, pour les divisions par zéro. */
    private static final LocalDate VIDE_DU = LocalDate.of(2030, 1, 1);
    private static final LocalDate VIDE_AU = LocalDate.of(2030, 12, 31);

    private static Connection connexion;
    private static StatistiqueDao dao;

    @BeforeAll
    static void preparerLaBase() throws SQLException {
        String url = System.getenv("TEST_DB_URL");
        assumeTrue(url != null && !url.isBlank(), "TEST_DB_URL absente : test sur PostgreSQL ignoré");
        String utilisateur = valeur("TEST_DB_USER", "assurflow");
        String motDePasse = valeur("TEST_DB_PASSWORD", "assurflow");

        Flyway.configure().dataSource(url, utilisateur, motDePasse)
                .locations("classpath:db/migration").load().migrate();

        connexion = DriverManager.getConnection(url, utilisateur, motDePasse);
        connexion.setAutoCommit(false);
        viderLesDonnees();
        insererLeJeuDeDonnees();
        dao = new StatistiqueDao(new StatistiqueDao.Connexion() {
            @Override
            public <R> R avec(StatistiqueDao.Travail<R> travail) {
                try {
                    return travail.executer(connexion);
                } catch (SQLException e) {
                    throw new IllegalStateException(e);
                }
            }
        });
    }

    @AfterAll
    static void annuler() throws SQLException {
        if (connexion != null) {
            connexion.rollback();
            connexion.close();
        }
    }

    @Test
    void chiffreAffairesDesPaiementsPayesDeLaPeriode() {
        // 300 + 300 + 450 (le 30/11/2026 est inclus) ; le paiement du 30/11/2025 est hors période
        assertEquals(new BigDecimal("1050.00"), dao.chiffreAffaires(DU, AU));
    }

    @Test
    void revenusParMoisAvecLesDouzeMois() {
        List<PointMensuel> points = dao.revenusParMois(DU, AU);

        assertEquals(12, points.size());
        assertEquals(0, montant(points, YearMonth.of(2025, 12)).signum());
        assertEquals(new BigDecimal("300.00"), montant(points, YearMonth.of(2026, 1)));
        assertEquals(new BigDecimal("300.00"), montant(points, YearMonth.of(2026, 7)));
        assertEquals(new BigDecimal("450.00"), montant(points, YearMonth.of(2026, 11)));
    }

    @Test
    void primesDesContratsActifs() {
        assertEquals(new BigDecimal("1050.00"), dao.primesContratsActifs());
    }

    @Test
    void indemnisationsVerseesEtSinistralite() {
        // 800 (date de l'historique) + 150 (sans historique : date de décision) ; 200 est hors période
        assertEquals(new BigDecimal("950.00"), dao.indemnisationsVersees(DU, AU));
        // 950 / 1050
        assertEquals(new BigDecimal("0.9048"), dao.tauxSinistralite(DU, AU));
    }

    @Test
    void delaiMoyenDeTraitement() {
        // 3 j, 1,5 j, 4 j et 1 j
        assertEquals(2.375, dao.delaiMoyenTraitementJours(DU, AU), 0.0001);
    }

    @Test
    void tauxDeRefusParmiLesSinistresDecides() {
        assertEquals(new BigDecimal("0.2500"), dao.tauxRefus(DU, AU));
    }

    @Test
    void tauxDeRenouvellementDesContratsArrivesAEcheance() {
        // CTR-T-2 renouvelé, CTR-T-4 non ; le résilié et celui en attente ne comptent pas
        assertEquals(new BigDecimal("0.5000"), dao.tauxRenouvellement(DU, AU));
    }

    @Test
    void tauxDesEcheancesEnAttenteDejaDepassees() {
        assertEquals(new BigDecimal("0.5000"), dao.tauxEcheancesEnRetard(LocalDate.of(2026, 11, 23)));
    }

    @Test
    void surUnePeriodeSansDonneeLesTauxSontNulsEtLesMontantsAZero() {
        assertEquals(0, dao.chiffreAffaires(VIDE_DU, VIDE_AU).signum());
        assertEquals(0, dao.indemnisationsVersees(VIDE_DU, VIDE_AU).signum());
        assertNull(dao.tauxSinistralite(VIDE_DU, VIDE_AU));
        assertNull(dao.delaiMoyenTraitementJours(VIDE_DU, VIDE_AU));
        assertNull(dao.tauxRefus(VIDE_DU, VIDE_AU));
        assertNull(dao.tauxRenouvellement(VIDE_DU, VIDE_AU));
    }

    private static BigDecimal montant(List<PointMensuel> points, YearMonth mois) {
        return points.stream().filter(p -> p.mois().equals(mois)).findFirst().orElseThrow().valeur();
    }

    private static String valeur(String variable, String defaut) {
        String v = System.getenv(variable);
        return v == null || v.isBlank() ? defaut : v;
    }

    /** Efface les données métier (dans la transaction du test, annulée à la fin). */
    private static void viderLesDonnees() throws SQLException {
        try (Statement st = connexion.createStatement()) {
            for (String table : List.of("piece_justificative", "commentaire_sinistre", "historique_statut_sinistre",
                    "sinistre", "paiement", "contrat_garantie", "contrat", "message_ia", "client", "utilisateur")) {
                st.executeUpdate("DELETE FROM " + table);
            }
        }
    }

    /**
     * Un client et un agent, six contrats (deux actifs, deux arrivés à échéance dont un
     * renouvelé), sept paiements et six sinistres.
     */
    private static void insererLeJeuDeDonnees() throws SQLException {
        long agent = inserer("INSERT INTO utilisateur (email, mot_de_passe_hash, nom, prenom, role)"
                + " VALUES ('agent@test.fr', 'x', 'Test', 'Agent', 'AGENT') RETURNING id");
        long utilisateur = inserer("INSERT INTO utilisateur (email, mot_de_passe_hash, nom, prenom, role)"
                + " VALUES ('client@test.fr', 'x', 'Test', 'Client', 'CLIENT') RETURNING id");
        long client = inserer("INSERT INTO client (utilisateur_id, numero_client, adresse, code_postal, ville,"
                + " date_naissance) VALUES (?, 'CLI-T00001', '1 rue de test', '75001', 'Paris', DATE '1990-01-01')"
                + " RETURNING id", utilisateur);

        long k1 = contrat("CTR-T-1", client, "AUTO", "ACTIF", "2026-01-01", "2026-12-31", "600.00", null);
        long k2 = contrat("CTR-T-2", client, "HABITATION", "EXPIRE", "2025-03-01", "2026-02-28", "400.00", null);
        long k3 = contrat("CTR-T-3", client, "HABITATION", "ACTIF", "2026-03-01", "2027-02-28", "450.00", k2);
        long k4 = contrat("CTR-T-4", client, "SANTE", "EXPIRE", "2025-06-01", "2026-05-31", "300.00", null);
        contrat("CTR-T-5", client, "AUTO", "RESILIE", "2025-07-01", "2026-06-30", "1000.00", null);
        contrat("CTR-T-6", client, "VOYAGE", "EN_ATTENTE", "2026-02-01", "2026-08-31", "200.00", null);

        paiement("PAY-T-1", k1, "300.00", "2026-01-01", "2026-01-05", "PAYE");
        paiement("PAY-T-2", k1, "300.00", "2026-07-01", "2026-07-02", "PAYE");
        paiement("PAY-T-3", k3, "450.00", "2026-11-30", "2026-11-30", "PAYE");
        paiement("PAY-T-4", k4, "300.00", "2025-11-30", "2025-11-30", "PAYE");
        paiement("PAY-T-5", k1, "100.00", "2026-01-10", null, "EN_ATTENTE");
        paiement("PAY-T-6", k3, "100.00", "2099-01-01", null, "EN_ATTENTE");
        paiement("PAY-T-7", k1, "50.00", "2026-02-01", null, "ANNULE");

        long s1 = sinistre("SIN-T-1", k1, "INDEMNISE", "800.00",
                LocalDateTime.of(2026, 2, 1, 10, 0), LocalDateTime.of(2026, 2, 4, 10, 0));
        historique(s1, agent, LocalDateTime.of(2026, 2, 20, 9, 0));
        sinistre("SIN-T-2", k1, "REFUSE", null,
                LocalDateTime.of(2026, 3, 1, 0, 0), LocalDateTime.of(2026, 3, 2, 12, 0));
        sinistre("SIN-T-3", k3, "ACCEPTE", null,
                LocalDateTime.of(2026, 5, 1, 0, 0), LocalDateTime.of(2026, 5, 5, 0, 0));
        sinistre("SIN-T-4", k3, "DECLARE", null, LocalDateTime.of(2026, 6, 1, 0, 0), null);
        long s5 = sinistre("SIN-T-5", k1, "INDEMNISE", "200.00",
                LocalDateTime.of(2025, 10, 1, 0, 0), LocalDateTime.of(2025, 10, 3, 0, 0));
        historique(s5, agent, LocalDateTime.of(2025, 10, 10, 9, 0));
        // indemnisé sans ligne d'historique : c'est la date de décision qui compte
        sinistre("SIN-T-6", k3, "INDEMNISE", "150.00",
                LocalDateTime.of(2026, 7, 31, 0, 0), LocalDateTime.of(2026, 8, 1, 0, 0));
    }

    private static long contrat(String numero, long client, String codeType, String statut, String debut,
                                String fin, String prime, Long origine) throws SQLException {
        return inserer("INSERT INTO contrat (numero, client_id, type_assurance_id, contrat_origine_id, date_debut,"
                + " date_fin, prime, frequence_paiement, statut)"
                + " SELECT ?, ?, t.id, ?, ?, ?, ?, 'ANNUELLE', ? FROM type_assurance t WHERE t.code = ? RETURNING id",
                numero, client, origine, Date.valueOf(debut), Date.valueOf(fin), new BigDecimal(prime), statut,
                codeType);
    }

    private static void paiement(String reference, long contrat, String montant, String echeance, String paiement,
                                 String statut) throws SQLException {
        inserer("INSERT INTO paiement (reference, contrat_id, montant, date_echeance, date_paiement, mode_paiement,"
                + " statut) VALUES (?, ?, ?, ?, ?, ?, ?) RETURNING id",
                reference, contrat, new BigDecimal(montant), Date.valueOf(echeance),
                paiement == null ? null : Date.valueOf(paiement), paiement == null ? null : "CARTE", statut);
    }

    private static long sinistre(String numero, long contrat, String statut, String indemnisation,
                                 LocalDateTime declaration, LocalDateTime decision) throws SQLException {
        return inserer("INSERT INTO sinistre (numero, contrat_id, garantie_id, type_sinistre, date_survenance,"
                + " date_declaration, description, montant_estime, statut, montant_indemnisation, date_decision)"
                + " SELECT ?, ?, g.id, 'VOL', DATE '2026-01-10', ?, 'Sinistre de test pour les statistiques.',"
                + " 100.00, ?, ?, ? FROM garantie g WHERE g.code = 'VOL' RETURNING id",
                numero, contrat, Timestamp.valueOf(declaration), statut,
                indemnisation == null ? null : new BigDecimal(indemnisation),
                decision == null ? null : Timestamp.valueOf(decision));
    }

    private static void historique(long sinistre, long auteur, LocalDateTime date) throws SQLException {
        inserer("INSERT INTO historique_statut_sinistre (sinistre_id, ancien_statut, nouveau_statut, auteur_id,"
                + " date_changement) VALUES (?, 'ACCEPTE', 'INDEMNISE', ?, ?) RETURNING id",
                sinistre, auteur, Timestamp.valueOf(date));
    }

    private static long inserer(String sql, Object... parametres) throws SQLException {
        try (PreparedStatement ps = connexion.prepareStatement(sql)) {
            for (int i = 0; i < parametres.length; i++) {
                ps.setObject(i + 1, parametres[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }
}
