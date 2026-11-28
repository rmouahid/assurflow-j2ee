package com.assurflow.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.assurflow.dao.StatistiqueDao;
import com.assurflow.model.StatutContrat;
import com.assurflow.model.StatutSinistre;
import com.assurflow.service.dto.TableauAdmin;
import com.assurflow.service.dto.TableauAgent;
import java.beans.IntrospectionException;
import java.beans.Introspector;
import java.beans.PropertyDescriptor;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class StatistiqueServiceTest {

    private static final LocalDate DU = LocalDate.of(2025, 12, 1);
    private static final LocalDate AU = LocalDate.of(2026, 11, 30);

    private final StatistiqueDao dao = mock(StatistiqueDao.class);
    private final StatistiqueService service = new StatistiqueService(dao);

    @Test
    void laPeriodeParDefautCouvreLesDouzeDerniersMoisEntiers() {
        assertEquals(LocalDate.of(2025, 12, 1), StatistiqueService.debutParDefaut(LocalDate.of(2026, 11, 23)));
        assertEquals(LocalDate.of(2026, 2, 1), StatistiqueService.debutParDefaut(LocalDate.of(2027, 1, 31)));
    }

    @Test
    void unePeriodeInverseeOuIncompleteEstRefusee() {
        RegleMetierException erreur = assertThrows(RegleMetierException.class, () -> service.tableauAgent(AU, DU));

        assertEquals("La date de début doit précéder la date de fin.", erreur.getMessage());
        assertThrows(RegleMetierException.class, () -> service.tableauAgent(null, AU));
        assertThrows(RegleMetierException.class, () -> service.tableauAgent(DU, null));
        verifyNoInteractions(dao);
    }

    @Test
    void unSeulJourEstUnePeriodeValide() {
        when(dao.contratsParStatut()).thenReturn(new EnumMap<>(StatutContrat.class));
        when(dao.sinistresParStatut(DU, DU)).thenReturn(new EnumMap<>(StatutSinistre.class));

        TableauAgent tableau = service.tableauAgent(DU, DU);

        assertEquals(DU, tableau.du());
        assertEquals(0L, tableau.contratsActifs());
    }

    @Test
    void lesChiffresClesSontTiresDesIndicateurs() {
        Map<StatutContrat, Long> contrats = new EnumMap<>(StatutContrat.class);
        contrats.put(StatutContrat.ACTIF, 12L);
        contrats.put(StatutContrat.RESILIE, 3L);
        Map<StatutSinistre, Long> sinistres = new EnumMap<>(StatutSinistre.class);
        sinistres.put(StatutSinistre.DECLARE, 2L);
        sinistres.put(StatutSinistre.EN_ANALYSE, 3L);
        sinistres.put(StatutSinistre.INDEMNISE, 4L);
        when(dao.clientsTotal()).thenReturn(40L);
        when(dao.nouveauxClients(DU, AU)).thenReturn(7L);
        when(dao.contratsParStatut()).thenReturn(contrats);
        when(dao.sinistresParStatut(DU, AU)).thenReturn(sinistres);

        TableauAgent tableau = service.tableauAgent(DU, AU);

        assertEquals(40L, tableau.clientsTotal());
        assertEquals(7L, tableau.nouveauxClients());
        assertEquals(12L, tableau.contratsActifs());
        // déclarés + en analyse ; les indemnisés sont terminés
        assertEquals(5L, tableau.sinistresEnCours());
        assertSame(contrats, tableau.contratsParStatut());
        assertSame(sinistres, tableau.sinistresParStatut());
    }

    @Test
    void leTableauEstLisibleEnEl() throws IntrospectionException {
        Set<String> proprietes = Arrays.stream(Introspector.getBeanInfo(TableauAgent.class, Object.class)
                        .getPropertyDescriptors())
                .filter(p -> p.getReadMethod() != null)
                .map(PropertyDescriptor::getName)
                .collect(Collectors.toSet());

        assertEquals(Set.of("du", "au", "clientsTotal", "nouveauxClients", "contratsActifs", "sinistresEnCours",
                "contratsParStatut", "contratsParMois", "sinistresParStatut", "sinistresParType", "clientsParType"),
                proprietes);
    }

    @Test
    void leTableauAdminReprendLActiviteEtLesIndicateursFinanciers() {
        when(dao.contratsParStatut()).thenReturn(new EnumMap<>(StatutContrat.class));
        when(dao.sinistresParStatut(DU, AU)).thenReturn(new EnumMap<>(StatutSinistre.class));
        when(dao.clientsTotal()).thenReturn(40L);
        when(dao.chiffreAffaires(DU, AU)).thenReturn(new BigDecimal("1050.00"));
        when(dao.indemnisationsVersees(DU, AU)).thenReturn(new BigDecimal("950.00"));
        when(dao.tauxRefus(DU, AU)).thenReturn(new BigDecimal("0.2500"));
        when(dao.delaiMoyenTraitementJours(DU, AU)).thenReturn(2.375);

        TableauAdmin tableau = service.tableauAdmin(DU, AU);

        assertEquals(40L, tableau.activite().clientsTotal());
        assertEquals(new BigDecimal("1050.00"), tableau.chiffreAffaires());
        assertEquals(new BigDecimal("950.00"), tableau.indemnisationsVersees());
        assertEquals(new BigDecimal("0.2500"), tableau.tauxRefus());
        assertEquals(2.375, tableau.delaiMoyenTraitementJours(), 0.0001);
        // rien à diviser : le DAO renvoie null, la page affichera « — »
        assertNull(tableau.tauxRenouvellement());
    }

    @Test
    void leTableauAdminRefuseUnePeriodeInversee() {
        RegleMetierException erreur = assertThrows(RegleMetierException.class, () -> service.tableauAdmin(AU, DU));

        assertEquals("La date de début doit précéder la date de fin.", erreur.getMessage());
        verifyNoInteractions(dao);
    }

    @Test
    void leTableauAdminEstLisibleEnEl() throws IntrospectionException {
        Set<String> proprietes = Arrays.stream(Introspector.getBeanInfo(TableauAdmin.class, Object.class)
                        .getPropertyDescriptors())
                .filter(p -> p.getReadMethod() != null)
                .map(PropertyDescriptor::getName)
                .collect(Collectors.toSet());

        assertEquals(Set.of("activite", "chiffreAffaires", "primesContratsActifs", "indemnisationsVersees",
                "revenusParMois", "tauxSinistralite", "tauxRefus", "tauxRenouvellement", "tauxEcheancesEnRetard",
                "delaiMoyenTraitementJours"), proprietes);
    }
}
