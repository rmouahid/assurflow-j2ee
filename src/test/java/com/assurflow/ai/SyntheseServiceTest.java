package com.assurflow.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.assurflow.dao.dto.PointMensuel;
import com.assurflow.model.StatutContrat;
import com.assurflow.model.StatutSinistre;
import com.assurflow.model.TypeSinistre;
import com.assurflow.service.dto.TableauAdmin;
import com.assurflow.service.dto.TableauAgent;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class SyntheseServiceTest {

    private static final Pattern DONNEE_PERSONNELLE =
            Pattern.compile("@|CLI-\\d|CTR-\\d|SIN-\\d|PAY-\\d", Pattern.CASE_INSENSITIVE);

    private final List<LlmMessage> recus = new ArrayList<>();
    private final List<String> consignes = new ArrayList<>();

    @Test
    void leTexteEnvoyeNeContientQueDesIndicateursAgreges() {
        SyntheseService service = new SyntheseService((consigne, messages, outils) -> {
            consignes.add(consigne);
            recus.addAll(messages);
            assertTrue(outils.isEmpty());
            return new LlmReponse("  Activité en hausse.\n\nSinistralité à surveiller.  ", List.of());
        });

        assertEquals("Activité en hausse.\n\nSinistralité à surveiller.", service.analyser(tableau()));

        assertEquals(1, recus.size());
        String texte = recus.get(0).contenu();
        assertFalse(DONNEE_PERSONNELLE.matcher(texte).find(), texte);
        assertTrue(texte.contains("Période : du 01/01/2026 au 28/02/2026."));
        assertTrue(texte.contains("Chiffre d'affaires encaissé sur la période : 300,00 €"));
        assertTrue(texte.contains("Contrats par statut (à ce jour) : EN_ATTENTE 1, ACTIF 4"));
        assertTrue(texte.contains("Clients ayant un contrat actif, par type d'assurance : Assurance automobile 3"));
        assertTrue(texte.contains("Revenus encaissés par mois : janvier 2026 300,00 €, février 2026 0,00 €"));
        assertTrue(texte.contains("Taux de sinistralité (indemnisations / primes encaissées) : non calculable"));
        assertTrue(texte.contains("Taux de refus des sinistres décidés : 25,0 %"));
        assertTrue(texte.contains("Délai moyen de traitement d'un sinistre : 2,5 jours"));
        assertTrue(consignes.get(0).contains("Ne cite que les chiffres fournis"));
        assertTrue(consignes.get(0).contains("3 à 5 paragraphes"));
    }

    @Test
    void reponseVideDonneUnMessage() {
        SyntheseService service = new SyntheseService((c, m, o) -> new LlmReponse(" ", List.of()));

        assertEquals(SyntheseService.SANS_REPONSE, service.analyser(tableau()));
    }

    @Test
    void sansCleLAnalyseEstIndisponible() {
        SyntheseService service = new SyntheseService(new LlmNonConfigure());

        assertFalse(service.estConfigure());
        assertEquals("L'assistant n'est pas configuré.",
                assertThrows(LlmIndisponibleException.class, () -> service.analyser(tableau())).getMessage());
    }

    static TableauAdmin tableau() {
        Map<StatutContrat, Long> contrats = new EnumMap<>(StatutContrat.class);
        contrats.put(StatutContrat.ACTIF, 4L);
        contrats.put(StatutContrat.EN_ATTENTE, 1L);
        Map<String, Long> clientsParType = new LinkedHashMap<>();
        clientsParType.put("Assurance automobile", 3L);
        TableauAgent activite = new TableauAgent(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 2, 28), 10, 2, 4, 1,
                contrats, List.of(new PointMensuel(YearMonth.of(2026, 1), new BigDecimal("2"))),
                new EnumMap<>(StatutSinistre.class), new EnumMap<>(TypeSinistre.class), clientsParType);
        List<PointMensuel> revenus = List.of(new PointMensuel(YearMonth.of(2026, 1), new BigDecimal("300.00")),
                new PointMensuel(YearMonth.of(2026, 2), BigDecimal.ZERO));
        return new TableauAdmin(activite, new BigDecimal("300.00"), new BigDecimal("1050.00"), BigDecimal.ZERO,
                revenus, null, new BigDecimal("0.2500"), new BigDecimal("0.5000"), new BigDecimal("0.1000"), 2.5);
    }
}
