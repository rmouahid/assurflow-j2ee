package com.assurflow.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.assurflow.dao.dto.PointMensuel;
import com.assurflow.model.StatutContrat;
import com.assurflow.model.StatutSinistre;
import com.assurflow.model.TypeSinistre;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * {@link StatistiqueDao} sur une vraie base PostgreSQL, avec des données connues.
 *
 * <p>Le test ne tourne que si la variable d'environnement {@code TEST_DB_URL} est définie
 * (avec {@code TEST_DB_USER} et {@code TEST_DB_PASSWORD}) ; la CI la fournit avec un service
 * PostgreSQL. En local :
 * <pre>TEST_DB_URL=jdbc:postgresql://localhost:5432/assurflow_test mvn verify</pre>
 *
 * <p>Les migrations Flyway sont appliquées, puis tout se passe dans <strong>une seule
 * transaction annulée à la fin</strong> : les données existantes sont effacées le temps du
 * test, remplacées par le jeu ci-dessous, et rien n'est jamais validé dans la base.
 */
class StatistiqueDaoBaseTest {

    private static final LocalDate DU = LocalDate.of(2025, 12, 1);
    private static final LocalDate AU = LocalDate.of(2026, 11, 30);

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
    void clientsTotalEtNouveauxClientsDeLaPeriode() {
        assertEquals(3L, dao.clientsTotal());
        // le client créé le 30/11/2025 à 23:00 est hors période
        assertEquals(2L, dao.nouveauxClients(DU, AU));
        assertEquals(1L, dao.nouveauxClients(LocalDate.of(2026, 6, 10), LocalDate.of(2026, 6, 10)));
    }

    @Test
    void clientsAvecUnContratActifParType() {
        Map<String, Long> attendu = new LinkedHashMap<>();
        attendu.put("Assurance automobile", 2L);
        attendu.put("Assurance habitation", 1L);
        attendu.put("Assurance professionnelle", 0L);
        attendu.put("Assurance santé", 0L);
        attendu.put("Assurance voyage", 0L);

        Map<String, Long> parType = dao.clientsParType();

        assertEquals(attendu, parType);
        assertEquals(List.copyOf(attendu.keySet()), List.copyOf(parType.keySet()));
    }

    @Test
    void contratsParStatut() {
        Map<StatutContrat, Long> parStatut = dao.contratsParStatut();

        assertEquals(3L, parStatut.get(StatutContrat.ACTIF));
        assertEquals(1L, parStatut.get(StatutContrat.EN_ATTENTE));
        assertEquals(1L, parStatut.get(StatutContrat.RESILIE));
        assertEquals(1L, parStatut.get(StatutContrat.EXPIRE));
        assertEquals(0L, parStatut.get(StatutContrat.SUSPENDU));
    }

    @Test
    void contratsCreesParMoisAvecLesDouzeMois() {
        List<PointMensuel> points = dao.contratsParMois(DU, AU);

        assertEquals(12, points.size());
        assertEquals(YearMonth.of(2025, 12), points.get(0).mois());
        assertEquals(0, points.get(0).valeur().intValue());
        assertEquals(2, valeur(points, YearMonth.of(2026, 1)));
        assertEquals(1, valeur(points, YearMonth.of(2026, 3)));
        assertEquals(1, valeur(points, YearMonth.of(2026, 6)));
        // créé le 30/11/2026 à 23:59 : dernier instant de la période, inclus
        assertEquals(1, valeur(points, YearMonth.of(2026, 11)));
        assertEquals(5, points.stream().map(PointMensuel::valeur).mapToInt(BigDecimal::intValue).sum());
    }

    @Test
    void sinistresDeLaPeriodeParStatutEtParType() {
        Map<StatutSinistre, Long> parStatut = dao.sinistresParStatut(DU, AU);
        Map<TypeSinistre, Long> parType = dao.sinistresParType(DU, AU);

        assertEquals(1L, parStatut.get(StatutSinistre.DECLARE));
        assertEquals(1L, parStatut.get(StatutSinistre.REFUSE));
        assertEquals(1L, parStatut.get(StatutSinistre.INDEMNISE));
        assertEquals(0L, parStatut.get(StatutSinistre.EN_ANALYSE));
        assertEquals(2L, parType.get(TypeSinistre.VOL));
        assertEquals(1L, parType.get(TypeSinistre.ACCIDENT));
        assertEquals(0L, parType.get(TypeSinistre.INCENDIE));
    }

    private static int valeur(List<PointMensuel> points, YearMonth mois) {
        return points.stream().filter(p -> p.mois().equals(mois)).findFirst().orElseThrow().valeur().intValue();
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
     * Trois clients (deux créés dans la période), six contrats, quatre sinistres (trois dans la période).
     */
    private static void insererLeJeuDeDonnees() throws SQLException {
        long c1 = client("c1@test.fr", "CLI-T00001", LocalDateTime.of(2026, 1, 15, 10, 0));
        long c2 = client("c2@test.fr", "CLI-T00002", LocalDateTime.of(2026, 6, 10, 9, 30));
        long c3 = client("c3@test.fr", "CLI-T00003", LocalDateTime.of(2025, 11, 30, 23, 0));

        long k1 = contrat("CTR-T-1", c1, "AUTO", "ACTIF", LocalDateTime.of(2026, 1, 20, 8, 0));
        contrat("CTR-T-2", c1, "HABITATION", "ACTIF", LocalDateTime.of(2026, 1, 25, 8, 0));
        long k3 = contrat("CTR-T-3", c2, "AUTO", "ACTIF", LocalDateTime.of(2026, 6, 15, 8, 0));
        contrat("CTR-T-4", c2, "AUTO", "RESILIE", LocalDateTime.of(2026, 3, 1, 8, 0));
        contrat("CTR-T-5", c3, "SANTE", "EN_ATTENTE", LocalDateTime.of(2025, 11, 30, 23, 0));
        contrat("CTR-T-6", c3, "VOYAGE", "EXPIRE", LocalDateTime.of(2026, 11, 30, 23, 59));

        sinistre("SIN-T-1", k1, "VOL", "DECLARE", LocalDateTime.of(2026, 2, 1, 12, 0));
        sinistre("SIN-T-2", k1, "ACCIDENT", "REFUSE", LocalDateTime.of(2026, 2, 10, 12, 0));
        sinistre("SIN-T-3", k3, "VOL", "INDEMNISE", LocalDateTime.of(2026, 7, 1, 12, 0));
        sinistre("SIN-T-4", k3, "VOL", "DECLARE", LocalDateTime.of(2025, 11, 15, 12, 0));
    }

    private static long client(String email, String numero, LocalDateTime creation) throws SQLException {
        long utilisateur = inserer("INSERT INTO utilisateur (email, mot_de_passe_hash, nom, prenom, role, date_creation)"
                + " VALUES (?, 'x', 'Test', 'Client', 'CLIENT', ?) RETURNING id", email, Timestamp.valueOf(creation));
        return inserer("INSERT INTO client (utilisateur_id, numero_client, adresse, code_postal, ville, date_naissance)"
                + " VALUES (?, ?, '1 rue de test', '75001', 'Paris', DATE '1990-01-01') RETURNING id",
                utilisateur, numero);
    }

    private static long contrat(String numero, long client, String codeType, String statut, LocalDateTime creation)
            throws SQLException {
        return inserer("INSERT INTO contrat (numero, client_id, type_assurance_id, date_debut, date_fin, prime,"
                + " frequence_paiement, statut, date_creation)"
                + " SELECT ?, ?, t.id, DATE '2026-01-01', DATE '2026-12-31', 500.00, 'ANNUELLE', ?, ?"
                + " FROM type_assurance t WHERE t.code = ? RETURNING id",
                numero, client, statut, Timestamp.valueOf(creation), codeType);
    }

    private static void sinistre(String numero, long contrat, String type, String statut, LocalDateTime declaration)
            throws SQLException {
        inserer("INSERT INTO sinistre (numero, contrat_id, garantie_id, type_sinistre, date_survenance,"
                + " date_declaration, description, montant_estime, statut)"
                + " SELECT ?, ?, g.id, ?, DATE '2026-01-10', ?, 'Sinistre de test pour les statistiques.', 100.00, ?"
                + " FROM garantie g WHERE g.code = 'VOL' RETURNING id",
                numero, contrat, type, Timestamp.valueOf(declaration), statut);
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
