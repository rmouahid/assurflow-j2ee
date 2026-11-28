package com.assurflow.db;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import com.assurflow.model.StatutContrat;
import com.assurflow.model.StatutSinistre;
import com.assurflow.model.TypeSinistre;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mindrot.jbcrypt.BCrypt;

/**
 * Vérifie le script {@code V8__demo_donnees.sql} sans base de données, en le lisant avec
 * le référentiel de {@code V6__referentiel.sql} : volumes et statuts attendus, et aucune
 * incohérence métier (garantie hors type, sinistre sur un contrat non actif ou hors
 * garanties du contrat, indemnisation au-dessus du plafond…).
 */
class DemoDonneesMigrationTest {

    /** Ligne de {@code demo_contrat}. */
    private record Contrat(int ordre, String email, String type, Set<String> garanties, String debut,
                           String frequence, StatutContrat statut, String motif, String echeances,
                           int impayes, String resiliation, String agent, Integer origine) {
    }

    /** Ligne de {@code demo_sinistre}. */
    private record Sinistre(int ordre, int contrat, String garantie, String type, int jours, BigDecimal montant,
                            StatutSinistre statut, BigDecimal indemnisation, String motif, String agent) {
    }

    private static final String TEXTE = "'((?:[^']|'')*)'";
    private static final String TEXTE_OU_NULL = "(NULL|" + TEXTE + ")";
    private static final String INTERVALLE_OU_NULL = "(NULL|INTERVAL '[^']*')";

    private static final Pattern LIGNE_CONTRAT = Pattern.compile(
            "\\((\\d+), '([^']+)', '(\\w+)', ARRAY\\[([^\\]]*)], " + INTERVALLE_OU_NULL + ", '(\\w+)', '(\\w+)', "
                    + TEXTE_OU_NULL + ", '(\\w+)', (\\d+), " + INTERVALLE_OU_NULL + ", (NULL|'[^']+'), (NULL|\\d+)\\)");
    private static final Pattern LIGNE_SINISTRE = Pattern.compile(
            "\\((\\d+), (\\d+), '(\\w+)', '(\\w+)', (\\d+), ([\\d.]+), '(\\w+)', (NULL|[\\d.]+), "
                    + TEXTE_OU_NULL + ", (NULL|'[^']+'), " + TEXTE + "\\)");
    private static final Pattern GARANTIE_V6 = Pattern.compile(
            "\\('(\\w+)', '[^']+',\\s*'(?:[^']|'')*',\\s*([\\d.]+), ([\\d.]+), ([\\d.]+)\\)");
    private static final Pattern LIAISON_V6 = Pattern.compile("\\('(\\w+)', '(\\w+)'\\)");
    private static final Pattern COMPTE = Pattern.compile(
            "\\('(client\\d+@assurflow\\.fr)', '(\\$2a\\$10\\$[^']{53})', '[^']+', '[^']+', '[^']+', 'CLIENT'\\)");

    private static String script;
    private static Map<Integer, Contrat> contrats;
    private static List<Sinistre> sinistres;
    /** Code de garantie → {plafond, franchise}. */
    private static Map<String, BigDecimal[]> garantiesV6;
    /** Code de type → codes des garanties disponibles. */
    private static Map<String, Set<String>> disponibles;

    private static String lire(String chemin) throws IOException {
        try (InputStream flux = DemoDonneesMigrationTest.class.getResourceAsStream(chemin)) {
            return new String(flux.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String texte(String brut) {
        return brut == null || brut.equals("NULL") ? null : brut.replaceAll("^'|'$", "").replace("''", "'");
    }

    @BeforeAll
    static void lireLesScripts() throws IOException {
        script = lire("/db/migration/V8__demo_donnees.sql");
        String referentiel = lire("/db/migration/V6__referentiel.sql");

        contrats = new LinkedHashMap<>();
        Matcher m = LIGNE_CONTRAT.matcher(script);
        while (m.find()) {
            Set<String> garanties = new HashSet<>();
            for (String code : m.group(4).split(",")) {
                garanties.add(code.trim().replace("'", ""));
            }
            Contrat c = new Contrat(Integer.parseInt(m.group(1)), m.group(2), m.group(3), garanties,
                    m.group(5).equals("NULL") ? null : m.group(5), m.group(6), StatutContrat.valueOf(m.group(7)),
                    texte(m.group(8)), m.group(10), Integer.parseInt(m.group(11)),
                    m.group(12).equals("NULL") ? null : m.group(12), texte(m.group(13)),
                    m.group(14).equals("NULL") ? null : Integer.valueOf(m.group(14)));
            contrats.put(c.ordre(), c);
        }

        sinistres = new ArrayList<>();
        m = LIGNE_SINISTRE.matcher(script);
        while (m.find()) {
            sinistres.add(new Sinistre(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), m.group(3),
                    m.group(4), Integer.parseInt(m.group(5)), new BigDecimal(m.group(6)),
                    StatutSinistre.valueOf(m.group(7)),
                    m.group(8).equals("NULL") ? null : new BigDecimal(m.group(8)),
                    texte(m.group(9)), texte(m.group(11))));
        }

        garantiesV6 = new HashMap<>();
        m = GARANTIE_V6.matcher(referentiel);
        while (m.find()) {
            garantiesV6.put(m.group(1), new BigDecimal[] {new BigDecimal(m.group(2)), new BigDecimal(m.group(3))});
        }
        disponibles = new HashMap<>();
        String liaisons = referentiel.substring(referentiel.indexOf("JOIN garantie g ON (t.code, g.code) IN"));
        m = LIAISON_V6.matcher(liaisons.substring(0, liaisons.indexOf(");")));
        while (m.find()) {
            disponibles.computeIfAbsent(m.group(1), k -> new HashSet<>()).add(m.group(2));
        }
    }

    @Test
    void leReferentielV6EstBienLu() {
        assertEquals(6, garantiesV6.size());
        assertEquals(5, disponibles.size());
    }

    // --- Comptes ---------------------------------------------------------------------------

    @Test
    void douzeNouveauxClientsPourQuinzeEnTout() {
        Matcher m = COMPTE.matcher(script);
        Set<String> emails = new HashSet<>();
        while (m.find()) {
            emails.add(m.group(1));
        }
        assertEquals(12, emails.size());
        for (int i = 4; i <= 15; i++) {
            assertTrue(emails.contains("client" + i + "@assurflow.fr"), "client" + i);
        }
    }

    @Test
    void lesNouveauxComptesOntLeMotDePasseDeDemoEtDesHashDifferents() {
        Matcher m = COMPTE.matcher(script);
        Set<String> hashs = new HashSet<>();
        while (m.find()) {
            assertTrue(BCrypt.checkpw("Client123!", m.group(2)), m.group(1));
            hashs.add(m.group(2));
        }
        assertEquals(12, hashs.size());
        assertFalse(script.contains("Client123!"), "mot de passe en clair dans le script");
    }

    // --- Contrats --------------------------------------------------------------------------

    @Test
    void trenteContratsDansTousLesStatutsEtTousLesTypes() {
        assertEquals(30, contrats.size());
        assertEquals(EnumSet.allOf(StatutContrat.class),
                contrats.values().stream().map(Contrat::statut).collect(Collectors.toCollection(
                        () -> EnumSet.noneOf(StatutContrat.class))));
        assertEquals(disponibles.keySet(), contrats.values().stream().map(Contrat::type).collect(Collectors.toSet()));
    }

    @Test
    void lesGarantiesDeChaqueContratSontProposeesParSonType() {
        for (Contrat c : contrats.values()) {
            assertFalse(c.garanties().isEmpty(), "contrat " + c.ordre());
            assertTrue(disponibles.get(c.type()).containsAll(c.garanties()), "contrat " + c.ordre() + " : garantie hors type");
        }
    }

    @Test
    void chaqueContratAppartientAUnClientDeDemo() {
        for (Contrat c : contrats.values()) {
            int numero = Integer.parseInt(c.email().replaceAll("\\D", ""));
            assertTrue(numero >= 1 && numero <= 15, "contrat " + c.ordre());
        }
    }

    @Test
    void lesEcheancesCorrespondentAuStatut() {
        for (Contrat c : contrats.values()) {
            String nom = "contrat " + c.ordre();
            switch (c.statut()) {
                case EN_ATTENTE -> assertEquals("AUCUNE", c.echeances(), nom);
                case ACTIF, EXPIRE -> assertEquals("ECHEANCES", c.echeances(), nom);
                case SUSPENDU -> {
                    assertEquals("ECHEANCES", c.echeances(), nom);
                    assertTrue(c.impayes() > 0, nom + " : une suspension vient d'impayés");
                }
                case RESILIE -> assertTrue(c.echeances().equals("AUCUNE") || c.echeances().equals("RESILIATION"), nom);
            }
            assertEquals(c.echeances().equals("RESILIATION"), c.resiliation() != null, nom);
            if (c.statut() == StatutContrat.EXPIRE) {
                assertEquals(0, c.impayes(), nom + " : un contrat expiré est entièrement payé");
            }
        }
    }

    @Test
    void lesContratsSuspendusOuResiliesOntUnMotifEtLesAutresNon() {
        for (Contrat c : contrats.values()) {
            boolean motifAttendu = c.statut() == StatutContrat.SUSPENDU || c.statut() == StatutContrat.RESILIE;
            assertEquals(motifAttendu, c.motif() != null, "contrat " + c.ordre());
            if (c.motif() != null) {
                assertTrue(c.motif().length() >= 5 && c.motif().length() <= 500, "contrat " + c.ordre());
            }
        }
    }

    @Test
    void seulesLesDemandesEnAttenteDuClientNOntPasDAgent() {
        for (Contrat c : contrats.values()) {
            if (c.agent() == null) {
                assertEquals(StatutContrat.EN_ATTENTE, c.statut(), "contrat " + c.ordre());
            }
        }
    }

    @Test
    void unRenouvellementSuitUnContratExpireDuMemeClientEtDuMemeType() {
        int renouvellements = 0;
        for (Contrat c : contrats.values()) {
            assertEquals(c.origine() == null, c.debut() != null, "contrat " + c.ordre());
            if (c.origine() != null) {
                Contrat origine = contrats.get(c.origine());
                assertNotNull(origine, "contrat " + c.ordre());
                assertEquals(StatutContrat.EXPIRE, origine.statut());
                assertEquals(origine.email(), c.email());
                assertEquals(origine.type(), c.type());
                renouvellements++;
            }
        }
        assertTrue(renouvellements >= 1);
        assertEquals(renouvellements, contrats.values().stream().map(Contrat::origine)
                .filter(o -> o != null).distinct().count(), "un contrat n'est renouvelé qu'une fois");
    }

    // --- Sinistres -------------------------------------------------------------------------

    @Test
    void vingtSinistresDansTousLesStatuts() {
        assertEquals(20, sinistres.size());
        assertEquals(EnumSet.allOf(StatutSinistre.class),
                sinistres.stream().map(Sinistre::statut).collect(Collectors.toCollection(
                        () -> EnumSet.noneOf(StatutSinistre.class))));
    }

    @Test
    void unSinistreConcerneUnContratActifEtUneGarantieDuContrat() {
        for (Sinistre s : sinistres) {
            Contrat c = contrats.get(s.contrat());
            assertNotNull(c, "sinistre " + s.ordre());
            assertEquals(StatutContrat.ACTIF, c.statut(), "sinistre " + s.ordre() + " sur un contrat non actif");
            assertTrue(c.garanties().contains(s.garantie()), "sinistre " + s.ordre() + " : garantie hors contrat");
            TypeSinistre.valueOf(s.type());
        }
    }

    @Test
    void lIndemnisationNeDepassePasLePlafondMoinsLaFranchiseNiLEstimation() {
        for (Sinistre s : sinistres) {
            String nom = "sinistre " + s.ordre();
            if (s.statut() == StatutSinistre.INDEMNISE) {
                assertNotNull(s.indemnisation(), nom);
                BigDecimal[] garantie = garantiesV6.get(s.garantie());
                assertTrue(s.indemnisation().compareTo(garantie[0].subtract(garantie[1])) <= 0, nom + " : plafond");
                assertTrue(s.indemnisation().compareTo(s.montant()) <= 0, nom + " : estimation");
                assertTrue(s.indemnisation().signum() > 0, nom);
            } else {
                assertNull(s.indemnisation(), nom);
            }
        }
    }

    @Test
    void lesChampsSuiventLeStatutDuSinistre() {
        for (Sinistre s : sinistres) {
            String nom = "sinistre " + s.ordre();
            assertEquals(s.statut() == StatutSinistre.REFUSE, s.motif() != null, nom + " : motif de refus");
            assertEquals(s.statut() != StatutSinistre.DECLARE, s.agent() != null, nom + " : agent traitant");
            int joursMinimum = switch (s.statut()) {
                case DECLARE -> 2;
                case EN_ANALYSE -> 3;
                case ACCEPTE, REFUSE -> 6;
                case INDEMNISE -> 10;
            };
            assertTrue(s.jours() >= joursMinimum, nom + " : l'historique tomberait dans le futur");
        }
    }

    // --- Règles générales ------------------------------------------------------------------

    @Test
    void lesDatesSontRelativesALaDateDExecution() {
        assertTrue(script.contains("CURRENT_DATE"));
        assertFalse(Pattern.compile("DATE '20\\d\\d").matcher(script).find(), "date absolue dans le script");
    }

    @Test
    void lesNumerosViennentDesSequencesDesGenerateurs() {
        for (String sequence : List.of("seq_numero_client", "seq_numero_contrat", "seq_reference_paiement",
                "seq_numero_sinistre")) {
            assertTrue(script.contains("nextval('" + sequence + "')"), sequence);
        }
        assertFalse(Pattern.compile("'(CLI|CTR|PAY|SIN)-\\d").matcher(script).find(), "numéro écrit en dur");
    }

    @Test
    void lesTablesTemporairesSontSupprimees() {
        assertTrue(script.contains("DROP TABLE demo_sinistre;"));
        assertTrue(script.contains("DROP TABLE demo_contrat;"));
    }
}
