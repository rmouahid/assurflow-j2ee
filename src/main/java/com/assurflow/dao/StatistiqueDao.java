package com.assurflow.dao;

import com.assurflow.dao.dto.PointMensuel;
import com.assurflow.model.StatutContrat;
import com.assurflow.model.StatutPaiement;
import com.assurflow.model.StatutSinistre;
import com.assurflow.model.TypeSinistre;
import com.assurflow.util.JpaUtil;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.Date;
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
 *
 * <p><strong>Taux</strong> : rendus avec 4 décimales, entre 0 et 1 (sauf la sinistralité, voir
 * {@link #tauxSinistralite}), ou {@code null} quand le dénominateur est nul ; la vue affiche alors « — ».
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

    /** Nombre de décimales des taux renvoyés (0,1234 soit 12,34 %). */
    static final int DECIMALES_TAUX = 4;

    static final String CHIFFRE_AFFAIRES = "SELECT COALESCE(SUM(montant), 0) FROM paiement"
            + " WHERE statut = ? AND date_paiement >= ? AND date_paiement <= ?";

    static final String REVENUS_PAR_MOIS = "SELECT CAST(EXTRACT(YEAR FROM date_paiement) AS INTEGER),"
            + " CAST(EXTRACT(MONTH FROM date_paiement) AS INTEGER), SUM(montant) FROM paiement"
            + " WHERE statut = ? AND date_paiement >= ? AND date_paiement <= ? GROUP BY 1, 2";

    static final String PRIMES_CONTRATS_ACTIFS = "SELECT COALESCE(SUM(prime), 0) FROM contrat WHERE statut = ?";

    // la date d'indemnisation est celle de l'historique, ou la date de décision s'il n'y a pas d'historique
    static final String INDEMNISATIONS_VERSEES = "SELECT COALESCE(SUM(s.montant_indemnisation), 0) FROM sinistre s"
            + " LEFT JOIN (SELECT sinistre_id, MAX(date_changement) AS date_indemnisation"
            + " FROM historique_statut_sinistre WHERE nouveau_statut = ? GROUP BY sinistre_id) h"
            + " ON h.sinistre_id = s.id"
            + " WHERE s.statut = ? AND COALESCE(h.date_indemnisation, s.date_decision) >= ?"
            + " AND COALESCE(h.date_indemnisation, s.date_decision) < ?";

    static final String DELAI_MOYEN_TRAITEMENT = "SELECT AVG(EXTRACT(EPOCH FROM (date_decision - date_declaration)))"
            + " / 86400 FROM sinistre WHERE date_decision >= ? AND date_decision < ?";

    static final String REFUSES_ET_DECIDES = "SELECT COALESCE(SUM(CASE WHEN statut = ? THEN 1 ELSE 0 END), 0),"
            + " COUNT(*) FROM sinistre WHERE date_decision >= ? AND date_decision < ? AND statut IN (?, ?, ?)";

    static final String RENOUVELES_ET_ECHUS = "SELECT COUNT(r.id), COUNT(*) FROM contrat c"
            + " LEFT JOIN contrat r ON r.contrat_origine_id = c.id"
            + " WHERE c.date_fin >= ? AND c.date_fin <= ? AND c.statut NOT IN (?, ?)";

    static final String ECHEANCES_EN_RETARD = "SELECT COALESCE(SUM(CASE WHEN date_echeance < ? THEN 1 ELSE 0 END), 0),"
            + " COUNT(*) FROM paiement WHERE statut = ?";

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

    // ---- indicateurs financiers et de performance (réservés à l'administrateur) ----

    /** Chiffre d'affaires : total des paiements {@code PAYE} dont la date de paiement est dans {@code [du, au]}. */
    public BigDecimal chiffreAffaires(LocalDate du, LocalDate au) {
        verifierPeriode(du, au);
        return connexion.avec(c -> montant(c, CHIFFRE_AFFAIRES, StatutPaiement.PAYE.name(), jour(du), jour(au)));
    }

    /**
     * Paiements encaissés chaque mois de la période {@code [du, au]}, dans l'ordre chronologique.
     * Chaque mois est présent, avec 0 s'il n'y a eu aucun paiement.
     */
    public List<PointMensuel> revenusParMois(LocalDate du, LocalDate au) {
        verifierPeriode(du, au);
        Map<YearMonth, BigDecimal> valeurs = connexion.avec(c -> {
            Map<YearMonth, BigDecimal> parMois = new HashMap<>();
            try (PreparedStatement ps = preparer(c, REVENUS_PAR_MOIS, StatutPaiement.PAYE.name(), jour(du), jour(au));
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    parMois.put(YearMonth.of(rs.getInt(1), rs.getInt(2)), rs.getBigDecimal(3));
                }
            }
            return parMois;
        });
        return completerMois(du, au, valeurs);
    }

    /** Somme des primes annuelles des contrats actuellement {@code ACTIF}. */
    public BigDecimal primesContratsActifs() {
        return connexion.avec(c -> montant(c, PRIMES_CONTRATS_ACTIFS, StatutContrat.ACTIF.name()));
    }

    /**
     * Total des indemnisations des sinistres indemnisés dans la période {@code [du, au]}. La date
     * retenue est celle du passage à {@code INDEMNISE} dans l'historique ; pour un sinistre sans
     * historique (données importées), c'est sa date de décision.
     */
    public BigDecimal indemnisationsVersees(LocalDate du, LocalDate au) {
        verifierPeriode(du, au);
        String indemnise = StatutSinistre.INDEMNISE.name();
        return connexion.avec(c -> montant(c, INDEMNISATIONS_VERSEES, indemnise, indemnise, debut(du), finExclue(au)));
    }

    /**
     * Taux de sinistralité de la période : indemnisations versées / primes encaissées
     * ({@link #chiffreAffaires}) ; {@code null} si aucune prime n'a été encaissée. C'est le seul
     * taux qui peut dépasser 1 : quand l'assureur a versé plus qu'il n'a encaissé.
     */
    public BigDecimal tauxSinistralite(LocalDate du, LocalDate au) {
        return taux(indemnisationsVersees(du, au), chiffreAffaires(du, au));
    }

    /**
     * Délai moyen en jours entre la déclaration et la décision (acceptation ou refus), pour
     * les sinistres décidés dans la période ; {@code null} si aucun ne l'a été.
     */
    public Double delaiMoyenTraitementJours(LocalDate du, LocalDate au) {
        verifierPeriode(du, au);
        return connexion.avec(c -> {
            try (PreparedStatement ps = preparer(c, DELAI_MOYEN_TRAITEMENT, debut(du), finExclue(au));
                 ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                double jours = rs.getDouble(1);
                return rs.wasNull() ? null : jours;
            }
        });
    }

    /**
     * Part des sinistres refusés parmi ceux décidés dans la période (acceptés, refusés ou
     * déjà indemnisés, selon leur date de décision) ; {@code null} si aucun n'a été décidé.
     */
    public BigDecimal tauxRefus(LocalDate du, LocalDate au) {
        verifierPeriode(du, au);
        return connexion.avec(c -> tauxCompte(c, REFUSES_ET_DECIDES, StatutSinistre.REFUSE.name(),
                debut(du), finExclue(au),
                StatutSinistre.ACCEPTE.name(), StatutSinistre.REFUSE.name(), StatutSinistre.INDEMNISE.name()));
    }

    /**
     * Part des contrats arrivés à échéance dans la période (date de fin dans {@code [du, au]})
     * qui ont été renouvelés. Les contrats résiliés ou jamais validés ({@code EN_ATTENTE}) ne
     * comptent pas ; {@code null} si aucun contrat n'arrive à échéance.
     */
    public BigDecimal tauxRenouvellement(LocalDate du, LocalDate au) {
        verifierPeriode(du, au);
        return connexion.avec(c -> tauxCompte(c, RENOUVELES_ET_ECHUS, jour(du), jour(au),
                StatutContrat.EN_ATTENTE.name(), StatutContrat.RESILIE.name()));
    }

    /**
     * Part des échéances {@code EN_ATTENTE} dont la date est dépassée ; {@code null} s'il n'y a
     * aucune échéance en attente.
     */
    public BigDecimal tauxEcheancesEnRetard() {
        return tauxEcheancesEnRetard(LocalDate.now());
    }

    BigDecimal tauxEcheancesEnRetard(LocalDate aujourdhui) {
        return connexion.avec(c -> tauxCompte(c, ECHEANCES_EN_RETARD, jour(aujourdhui),
                StatutPaiement.EN_ATTENTE.name()));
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

    /** Un jour, pour les colonnes {@code DATE} (comparées avec des bornes incluses). */
    static Date jour(LocalDate date) {
        return Date.valueOf(date);
    }

    /** Exécute une requête qui renvoie un montant ; 0 si elle ne renvoie rien. */
    static BigDecimal montant(Connection c, String sql, Object... parametres) throws SQLException {
        try (PreparedStatement ps = preparer(c, sql, parametres); ResultSet rs = ps.executeQuery()) {
            BigDecimal valeur = rs.next() ? rs.getBigDecimal(1) : null;
            return valeur == null ? BigDecimal.ZERO : valeur;
        }
    }

    /** Exécute une requête qui renvoie (numérateur, dénominateur) et en fait un taux. */
    static BigDecimal tauxCompte(Connection c, String sql, Object... parametres) throws SQLException {
        try (PreparedStatement ps = preparer(c, sql, parametres); ResultSet rs = ps.executeQuery()) {
            return rs.next() ? taux(rs.getLong(1), rs.getLong(2)) : null;
        }
    }

    static BigDecimal taux(long numerateur, long denominateur) {
        return taux(BigDecimal.valueOf(numerateur), BigDecimal.valueOf(denominateur));
    }

    /** {@code numerateur / denominateur} à {@value #DECIMALES_TAUX} décimales ; {@code null} si on divise par 0. */
    static BigDecimal taux(BigDecimal numerateur, BigDecimal denominateur) {
        if (denominateur == null || denominateur.signum() == 0) {
            return null;
        }
        return numerateur.divide(denominateur, DECIMALES_TAUX, RoundingMode.HALF_UP);
    }
}
