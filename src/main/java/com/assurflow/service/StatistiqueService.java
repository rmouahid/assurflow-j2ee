package com.assurflow.service;

import com.assurflow.dao.StatistiqueDao;
import com.assurflow.model.StatutContrat;
import com.assurflow.model.StatutSinistre;
import com.assurflow.service.dto.TableauAdmin;
import com.assurflow.service.dto.TableauAgent;
import java.time.LocalDate;
import java.util.Map;

/**
 * Statistiques des tableaux de bord (document de conception, section 9). Les chiffres viennent
 * de {@link StatistiqueDao}, en JDBC ; ce service vérifie la période et assemble ce que
 * l'écran affiche.
 */
public class StatistiqueService {

    static final String PERIODE_INVALIDE = "La date de début doit précéder la date de fin.";

    private final StatistiqueDao statistiqueDao;

    public StatistiqueService() {
        this(new StatistiqueDao());
    }

    StatistiqueService(StatistiqueDao statistiqueDao) {
        this.statistiqueDao = statistiqueDao;
    }

    /**
     * Début de la période par défaut, les 12 derniers mois : le 1er du mois d'il y a 11 mois
     * (le 23/11/2026 donne le 01/12/2025), pour avoir 12 mois entiers sur la courbe.
     */
    public static LocalDate debutParDefaut(LocalDate aujourdhui) {
        return aujourdhui.minusMonths(11).withDayOfMonth(1);
    }

    /**
     * Tableau de bord de l'agent sur la période {@code [du, au]}, bornes incluses. Une période
     * d'un seul jour ({@code du} = {@code au}) est acceptée.
     *
     * @throws RegleMetierException si une des deux dates manque ou si {@code au} est avant {@code du}
     */
    public TableauAgent tableauAgent(LocalDate du, LocalDate au) {
        if (du == null || au == null || au.isBefore(du)) {
            throw new RegleMetierException(PERIODE_INVALIDE);
        }
        Map<StatutContrat, Long> contrats = statistiqueDao.contratsParStatut();
        Map<StatutSinistre, Long> sinistres = statistiqueDao.sinistresParStatut(du, au);
        long enCours = sinistres.getOrDefault(StatutSinistre.DECLARE, 0L)
                + sinistres.getOrDefault(StatutSinistre.EN_ANALYSE, 0L);

        return new TableauAgent(du, au,
                statistiqueDao.clientsTotal(),
                statistiqueDao.nouveauxClients(du, au),
                contrats.getOrDefault(StatutContrat.ACTIF, 0L),
                enCours,
                contrats,
                statistiqueDao.contratsParMois(du, au),
                sinistres,
                statistiqueDao.sinistresParType(du, au),
                statistiqueDao.clientsParType());
    }

    /**
     * Statistiques globales de l'administrateur sur la période {@code [du, au]} : le tableau de
     * l'agent ({@link #tableauAgent}, qui vérifie la période) et les indicateurs financiers et de
     * performance de {@link StatistiqueDao}.
     *
     * @throws RegleMetierException si une des deux dates manque ou si {@code au} est avant {@code du}
     */
    public TableauAdmin tableauAdmin(LocalDate du, LocalDate au) {
        TableauAgent activite = tableauAgent(du, au);
        return new TableauAdmin(activite,
                statistiqueDao.chiffreAffaires(du, au),
                statistiqueDao.primesContratsActifs(),
                statistiqueDao.indemnisationsVersees(du, au),
                statistiqueDao.revenusParMois(du, au),
                statistiqueDao.tauxSinistralite(du, au),
                statistiqueDao.tauxRefus(du, au),
                statistiqueDao.tauxRenouvellement(du, au),
                statistiqueDao.tauxEcheancesEnRetard(),
                statistiqueDao.delaiMoyenTraitementJours(du, au));
    }
}
