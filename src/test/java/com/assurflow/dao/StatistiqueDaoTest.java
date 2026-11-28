package com.assurflow.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.assurflow.dao.dto.PointMensuel;
import com.assurflow.model.StatutContrat;
import com.assurflow.model.StatutSinistre;
import com.assurflow.model.TypeSinistre;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@link StatistiqueDao} sans base : liaison des paramètres, lecture des résultats et
 * complétion des mois. Les requêtes elles-mêmes sont vérifiées sur PostgreSQL par
 * {@link StatistiqueDaoBaseTest}.
 */
class StatistiqueDaoTest {

    private static final LocalDate DU = LocalDate.of(2025, 12, 1);
    private static final LocalDate AU = LocalDate.of(2026, 11, 30);

    private final Connection connexion = mock(Connection.class);
    private final PreparedStatement ps = mock(PreparedStatement.class);
    private final ResultSet rs = mock(ResultSet.class);
    private final StatistiqueDao dao = new StatistiqueDao(new StatistiqueDao.Connexion() {
        @Override
        public <R> R avec(StatistiqueDao.Travail<R> travail) {
            try {
                return travail.executer(connexion);
            } catch (SQLException e) {
                throw new IllegalStateException(e);
            }
        }
    });

    @BeforeEach
    void preparer() throws SQLException {
        when(connexion.prepareStatement(anyString())).thenReturn(ps);
        when(ps.executeQuery()).thenReturn(rs);
    }

    @Test
    void lesDouzeMoisDUnePeriodeDUnAnSontPresentsMemeSansDonnee() {
        List<PointMensuel> points = StatistiqueDao.completerMois(DU, AU,
                Map.of(YearMonth.of(2026, 3), BigDecimal.valueOf(4)));

        assertEquals(12, points.size());
        assertEquals(YearMonth.of(2025, 12), points.get(0).mois());
        assertEquals(YearMonth.of(2026, 11), points.get(11).mois());
        assertEquals(BigDecimal.valueOf(4), points.get(3).valeur());
        assertEquals(11, points.stream().filter(p -> p.valeur().signum() == 0).count());
    }

    @Test
    void unePeriodeDansUnSeulMoisDonneUnPoint() {
        assertEquals(List.of(new PointMensuel(YearMonth.of(2026, 2), BigDecimal.ZERO)),
                StatistiqueDao.completerMois(LocalDate.of(2026, 2, 3), LocalDate.of(2026, 2, 20), Map.of()));
    }

    @Test
    void unePeriodeInverseeOuIncompleteEstRefusee() {
        assertThrows(IllegalArgumentException.class, () -> dao.contratsParMois(AU, DU));
        assertThrows(IllegalArgumentException.class, () -> dao.nouveauxClients(null, AU));
        assertThrows(IllegalArgumentException.class, () -> dao.sinistresParType(DU, null));
    }

    @Test
    void laPeriodeIncluseDuEtAuEstLieeEnParametres() throws SQLException {
        when(rs.next()).thenReturn(true);
        when(rs.getLong(1)).thenReturn(3L);

        assertEquals(3L, dao.nouveauxClients(DU, AU));

        verify(connexion).prepareStatement(StatistiqueDao.NOUVEAUX_CLIENTS);
        verify(ps).setObject(1, Timestamp.valueOf(LocalDateTime.of(2025, 12, 1, 0, 0)));
        verify(ps).setObject(2, Timestamp.valueOf(LocalDateTime.of(2026, 12, 1, 0, 0)));
    }

    @Test
    void chaqueStatutDeContratEstPresentAvecZeroParDefaut() throws SQLException {
        when(rs.next()).thenReturn(true, true, false);
        when(rs.getString(1)).thenReturn("ACTIF", "INCONNU");
        when(rs.getLong(2)).thenReturn(7L, 99L);

        Map<StatutContrat, Long> parStatut = dao.contratsParStatut();

        assertEquals(StatutContrat.values().length, parStatut.size());
        assertEquals(7L, parStatut.get(StatutContrat.ACTIF));
        assertEquals(0L, parStatut.get(StatutContrat.EXPIRE));
    }

    @Test
    void chaqueStatutEtChaqueTypeDeSinistreSontPresents() throws SQLException {
        when(rs.next()).thenReturn(false);

        Map<StatutSinistre, Long> parStatut = dao.sinistresParStatut(DU, AU);
        Map<TypeSinistre, Long> parType = dao.sinistresParType(DU, AU);

        assertEquals(StatutSinistre.values().length, parStatut.size());
        assertEquals(TypeSinistre.values().length, parType.size());
        assertFalse(parType.values().stream().anyMatch(n -> n != 0L));
    }

    @Test
    void lesClientsParTypeFiltrentSurLeStatutActifPasseEnParametre() throws SQLException {
        when(rs.next()).thenReturn(true, true, false);
        when(rs.getString(1)).thenReturn("Assurance automobile", "Assurance voyage");
        when(rs.getLong(2)).thenReturn(2L, 0L);

        assertEquals(Map.of("Assurance automobile", 2L, "Assurance voyage", 0L), dao.clientsParType());
        verify(ps).setString(1, "ACTIF");
    }

    @Test
    void lesContratsParMoisSontLusPuisCompletes() throws SQLException {
        when(rs.next()).thenReturn(true, false);
        when(rs.getInt(1)).thenReturn(2026);
        when(rs.getInt(2)).thenReturn(5);
        when(rs.getLong(3)).thenReturn(6L);

        List<PointMensuel> points = dao.contratsParMois(DU, AU);

        assertEquals(12, points.size());
        assertEquals(new PointMensuel(YearMonth.of(2026, 5), BigDecimal.valueOf(6)), points.get(5));
    }

    /** Aucune requête n'a de place pour une valeur concaténée : toutes les valeurs sont des « ? ». */
    @Test
    void aucuneRequeteNeContientDeValeurLitterale() throws IllegalAccessException {
        for (Field champ : StatistiqueDao.class.getDeclaredFields()) {
            if (champ.getType() == String.class && Modifier.isStatic(champ.getModifiers())) {
                String sql = (String) champ.get(null);
                assertFalse(sql.contains("'"), champ.getName() + " contient une valeur littérale : " + sql);
            }
        }
    }

    // ---- indicateurs financiers et de performance ----

    @Test
    void unTauxSansDenominateurEstNull() {
        assertNull(StatistiqueDao.taux(0, 0));
        assertNull(StatistiqueDao.taux(3, 0));
        assertNull(StatistiqueDao.taux(BigDecimal.TEN, BigDecimal.ZERO));
        assertNull(StatistiqueDao.taux(BigDecimal.TEN, null));
    }

    @Test
    void unTauxEstArrondiAQuatreDecimales() {
        assertEquals(new BigDecimal("0.3333"), StatistiqueDao.taux(1, 3));
        assertEquals(new BigDecimal("0.0000"), StatistiqueDao.taux(0, 7));
        assertEquals(new BigDecimal("1.0000"), StatistiqueDao.taux(5, 5));
    }

    @Test
    void lesBornesDuChiffreDAffairesSontDesJoursInclus() throws SQLException {
        when(rs.next()).thenReturn(true);
        when(rs.getBigDecimal(1)).thenReturn(new BigDecimal("1050.00"));

        assertEquals(new BigDecimal("1050.00"), dao.chiffreAffaires(DU, AU));
        verify(ps).setObject(1, "PAYE");
        verify(ps).setObject(2, Date.valueOf(DU));
        verify(ps).setObject(3, Date.valueOf(AU));
    }

    @Test
    void sansPrimeEncaisseeLaSinistraliteEstNulle() throws SQLException {
        when(rs.next()).thenReturn(true);
        when(rs.getBigDecimal(1)).thenReturn(BigDecimal.ZERO);

        assertEquals(BigDecimal.ZERO, dao.chiffreAffaires(DU, AU));
        assertNull(dao.tauxSinistralite(DU, AU));
    }

    @Test
    void sansSinistreDecideLeTauxDeRefusEstNull() throws SQLException {
        when(rs.next()).thenReturn(true);
        when(rs.getLong(1)).thenReturn(0L);
        when(rs.getLong(2)).thenReturn(0L);

        assertNull(dao.tauxRefus(DU, AU));
        verify(ps).setObject(1, "REFUSE");
        verify(ps).setObject(4, "ACCEPTE");
    }

    @Test
    void sansSinistreDecideLeDelaiMoyenEstNull() throws SQLException {
        when(rs.next()).thenReturn(true);
        when(rs.getDouble(1)).thenReturn(0.0);
        when(rs.wasNull()).thenReturn(true);

        assertNull(dao.delaiMoyenTraitementJours(DU, AU));
    }

    @Test
    void lesEcheancesEnRetardSontCompareesAAujourdhui() throws SQLException {
        LocalDate aujourdhui = LocalDate.of(2026, 11, 23);
        when(rs.next()).thenReturn(true);
        when(rs.getLong(1)).thenReturn(1L);
        when(rs.getLong(2)).thenReturn(4L);

        assertEquals(new BigDecimal("0.2500"), dao.tauxEcheancesEnRetard(aujourdhui));
        verify(ps).setObject(1, Date.valueOf(aujourdhui));
        verify(ps).setObject(2, "EN_ATTENTE");
    }

    @Test
    void lesIndicateursFinanciersRefusentUnePeriodeInvalide() {
        assertThrows(IllegalArgumentException.class, () -> dao.chiffreAffaires(AU, DU));
        assertThrows(IllegalArgumentException.class, () -> dao.tauxRenouvellement(null, AU));
        assertThrows(IllegalArgumentException.class, () -> dao.revenusParMois(DU, null));
    }
}
