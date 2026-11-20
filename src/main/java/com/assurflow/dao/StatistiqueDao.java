package com.assurflow.dao;

import com.assurflow.dao.dto.PointMensuel;
import com.assurflow.model.StatutContrat;
import com.assurflow.model.StatutSinistre;
import com.assurflow.model.TypeSinistre;
import com.assurflow.util.JpaUtil;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.hibernate.Session;

/**
 * Indicateurs des tableaux de bord, en <strong>JDBC pur</strong> (document de conception,
 * sections 3 et 9) : uniquement des {@link PreparedStatement}, aucune valeur n'est jamais
 * concaténée dans une requête.
 *
 * <p><strong>Connexion</strong> : par défaut, celle de l'{@code EntityManager} de la requête
 * en cours, obtenue par {@code em.unwrap(Session.class).doReturningWork(…)}. Les requêtes
 * voient donc les mêmes données que le reste de la requête HTTP, et la connexion reste gérée
 * (et rendue au pool) par Hibernate : ce DAO ne la ferme jamais. Les tests fournissent leur
 * propre {@link Connexion}.
 *
 * <p><strong>Périodes</strong> : {@code du} et {@code au} sont inclus tous les deux. Pour une
 * colonne horodatée, la période couvre de {@code du} à 00:00 jusqu'à {@code au} à 23:59:59.
 */
public class StatistiqueDao {

    /** Fournit une connexion JDBC le temps d'un travail. */
    public interface Connexion {
        <R> R avec(Travail<R> travail);
    }

    /** Travail JDBC sur une connexion qu'il ne doit pas fermer. */
    @FunctionalInterface
    public interface Travail<R> {
        R executer(Connection connexion) throws SQLException;
    }

    /** Connexion de l'{@code EntityManager} de la requête en cours. */
    static final Connexion CONNEXION_DE_LA_REQUETE = new Connexion() {
        @Override
        public <R> R avec(Travail<R> travail) {
            return JpaUtil.em().unwrap(Session.class).doReturningWork(travail::executer);
        }
    };

    static final String CLIENTS_TOTAL = "SELECT COUNT(*) FROM client";

    static final String NOUVEAUX_CLIENTS = "SELECT COUNT(*) FROM client cl"
            + " JOIN utilisateur u ON u.id = cl.utilisateur_id"
            + " WHERE u.date_creation >= ? AND u.date_creation < ?";

    static final String CLIENTS_PAR_TYPE = "SELECT t.nom, COUNT(DISTINCT c.client_id) FROM type_assurance t"
            + " LEFT JOIN contrat c ON c.type_assurance_id = t.id AND c.statut = ?"
            + " GROUP BY t.id, t.nom ORDER BY t.nom, t.id";

    static final String CONTRATS_PAR_STATUT = "SELECT statut, COUNT(*) FROM contrat GROUP BY statut";

    static final String CONTRATS_PAR_MOIS = "SELECT CAST(EXTRACT(YEAR FROM date_creation) AS INTEGER),"
            + " CAST(EXTRACT(MONTH FROM date_creation) AS INTEGER), COUNT(*) FROM contrat"
            + " WHERE date_creation >= ? AND date_creation < ? GROUP BY 1, 2";

    static final String SINISTRES_PAR_STATUT = "SELECT statut, COUNT(*) FROM sinistre"
            + " WHERE date_declaration >= ? AND date_declaration < ? GROUP BY statut";

    static final String SINISTRES_PAR_TYPE = "SELECT type_sinistre, COUNT(*) FROM sinistre"
            + " WHERE date_declaration >= ? AND date_declaration < ? GROUP BY type_sinistre";

    private final Connexion connexion;

    public StatistiqueDao() {
        this(CONNEXION_DE_LA_REQUETE);
    }

    public StatistiqueDao(Connexion connexion) {
        this.connexion = connexion;
    }

    /** Nombre total de clients. */
    public long clientsTotal() {
        return connexion.avec(c -> compter(c, CLIENTS_TOTAL));
    }

    /** Clients dont le compte a été créé dans la période {@code [du, au]}. */
    public long nouveauxClients(LocalDate du, LocalDate au) {
        verifierPeriode(du, au);
        return connexion.avec(c -> compter(c, NOUVEAUX_CLIENTS, debut(du), finExclue(au)));
    }

    /**
     * Nombre de clients ayant au moins un contrat {@code ACTIF}, par nom de type d'assurance,
     * triés par nom. Tous les types y sont, même sans client (valeur 0) ; un client qui a des
     * contrats actifs de deux types compte dans les deux.
     */
    public Map<String, Long> clientsParType() {
        return connexion.avec(c -> {
            Map<String, Long> resultat = new LinkedHashMap<>();
            try (PreparedStatement ps = c.prepareStatement(CLIENTS_PAR_TYPE)) {
                ps.setString(1, StatutContrat.ACTIF.name());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        resultat.merge(rs.getString(1), rs.getLong(2), Long::sum);
                    }
                }
            }
            return resultat;
        });
    }

    /** Nombre de contrats par statut, tous statuts confondus ; chaque statut est présent (0 si aucun). */
    public Map<StatutContrat, Long> contratsParStatut() {
        return connexion.avec(c -> parEnum(c, CONTRATS_PAR_STATUT, StatutContrat.class));
    }

    /**
     * Contrats créés chaque mois de la période {@code [du, au]}, dans l'ordre chronologique.
     * Chaque mois de la période est présent, avec 0 s'il n'y a eu aucune création.
     */
    public List<PointMensuel> contratsParMois(LocalDate du, LocalDate au) {
        verifierPeriode(du, au);
        Map<YearMonth, BigDecimal> valeurs = connexion.avec(c -> {
            Map<YearMonth, BigDecimal> parMois = new HashMap<>();
            try (PreparedStatement ps = c.prepareStatement(CONTRATS_PAR_MOIS)) {
                ps.setTimestamp(1, debut(du));
                ps.setTimestamp(2, finExclue(au));
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        parMois.put(YearMonth.of(rs.getInt(1), rs.getInt(2)), BigDecimal.valueOf(rs.getLong(3)));
                    }
                }
            }
            return parMois;
        });
        return completerMois(du, au, valeurs);
    }

    /** Sinistres déclarés dans la période {@code [du, au]}, par statut ; chaque statut est présent. */
    public Map<StatutSinistre, Long> sinistresParStatut(LocalDate du, LocalDate au) {
        verifierPeriode(du, au);
        return connexion.avec(c -> parEnum(c, SINISTRES_PAR_STATUT, StatutSinistre.class, debut(du), finExclue(au)));
    }

    /** Sinistres déclarés dans la période {@code [du, au]}, par type ; chaque type est présent. */
    public Map<TypeSinistre, Long> sinistresParType(LocalDate du, LocalDate au) {
        verifierPeriode(du, au);
        return connexion.avec(c -> parEnum(c, SINISTRES_PAR_TYPE, TypeSinistre.class, debut(du), finExclue(au)));
    }

    /**
     * Un point par mois de {@code du} à {@code au} inclus, dans l'ordre ; un mois absent de
     * {@code valeurs} vaut 0. Une période du 1er décembre au 30 novembre donne 12 points.
     */
    static List<PointMensuel> completerMois(LocalDate du, LocalDate au, Map<YearMonth, BigDecimal> valeurs) {
        List<PointMensuel> points = new ArrayList<>();
        YearMonth dernier = YearMonth.from(au);
        for (YearMonth mois = YearMonth.from(du); !mois.isAfter(dernier); mois = mois.plusMonths(1)) {
            points.add(new PointMensuel(mois, valeurs.getOrDefault(mois, BigDecimal.ZERO)));
        }
        return points;
    }

    /** Début de la période : {@code du} à minuit. */
    static Timestamp debut(LocalDate du) {
        return Timestamp.valueOf(du.atStartOfDay());
    }

    /** Fin exclue de la période : le lendemain de {@code au} à minuit. */
    static Timestamp finExclue(LocalDate au) {
        return Timestamp.valueOf(au.plusDays(1).atStartOfDay());
    }

    static void verifierPeriode(LocalDate du, LocalDate au) {
        if (du == null || au == null || au.isBefore(du)) {
            throw new IllegalArgumentException("Période invalide : du " + du + " au " + au);
        }
    }

    /** Exécute un {@code COUNT} et renvoie sa valeur. */
    static long compter(Connection c, String sql, Object... parametres) throws SQLException {
        try (PreparedStatement ps = preparer(c, sql, parametres); ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getLong(1) : 0L;
        }
    }

    /**
     * Exécute une requête qui renvoie (nom d'une constante, nombre) et la range dans une map où
     * toutes les constantes de l'enum sont présentes, à 0 par défaut. Une valeur inconnue de
     * l'enum (donnée corrompue) est ignorée.
     */
    static <E extends Enum<E>> Map<E, Long> parEnum(Connection c, String sql, Class<E> type,
                                                     Object... parametres) throws SQLException {
        Map<E, Long> resultat = new EnumMap<>(type);
        for (E constante : type.getEnumConstants()) {
            resultat.put(constante, 0L);
        }
        try (PreparedStatement ps = preparer(c, sql, parametres); ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                String nom = rs.getString(1);
                for (E constante : type.getEnumConstants()) {
                    if (constante.name().equals(nom)) {
                        resultat.put(constante, rs.getLong(2));
                    }
                }
            }
        }
        return resultat;
    }

    /** Prépare {@code sql} et lie chaque paramètre par sa position. */
    static PreparedStatement preparer(Connection c, String sql, Object... parametres) throws SQLException {
        PreparedStatement ps = c.prepareStatement(sql);
        try {
            for (int i = 0; i < parametres.length; i++) {
                ps.setObject(i + 1, parametres[i]);
            }
            return ps;
        } catch (SQLException | RuntimeException e) {
            ps.close();
            throw e;
        }
    }
}
