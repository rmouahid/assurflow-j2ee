package com.assurflow.db;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mindrot.jbcrypt.BCrypt;

/**
 * Vérifie le script {@code V7__demo_comptes.sql} sans base de données : chaque hash
 * correspond au mot de passe documenté, et aucun mot de passe n'est écrit en clair.
 */
class DemoComptesMigrationTest {

    /** Compte de démonstration attendu : e-mail → mot de passe, prénom, nom, rôle. */
    private record Compte(String motDePasse, String prenom, String nom, String role) {
    }

    private static final Map<String, Compte> ATTENDUS = new LinkedHashMap<>();

    static {
        ATTENDUS.put("admin@assurflow.fr", new Compte("Admin123!", "Alice", "Martin", "ADMIN"));
        ATTENDUS.put("agent1@assurflow.fr", new Compte("Agent123!", "Bruno", "Leroy", "AGENT"));
        ATTENDUS.put("agent2@assurflow.fr", new Compte("Agent123!", "Chloé", "Petit", "AGENT"));
        ATTENDUS.put("client1@assurflow.fr", new Compte("Client123!", "David", "Moreau", "CLIENT"));
        ATTENDUS.put("client2@assurflow.fr", new Compte("Client123!", "Emma", "Garcia", "CLIENT"));
        ATTENDUS.put("client3@assurflow.fr", new Compte("Client123!", "Farid", "Benali", "CLIENT"));
    }

    /** Une ligne de l'INSERT : ('email', 'hash', 'nom', 'prenom', 'ROLE'). */
    private static final Pattern LIGNE = Pattern.compile(
            "\\('([^']+)',\\s*'([^']+)',\\s*'([^']+)',\\s*'([^']+)',\\s*'(ADMIN|AGENT|CLIENT)'\\)");

    private static String script;

    @BeforeAll
    static void lireLeScript() throws IOException {
        try (InputStream flux = DemoComptesMigrationTest.class.getResourceAsStream(
                "/db/migration/V7__demo_comptes.sql")) {
            script = new String(flux.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void lesSixComptesDuTableauSontCrees() {
        Matcher m = LIGNE.matcher(script);
        Map<String, String[]> trouves = new LinkedHashMap<>();
        while (m.find()) {
            trouves.put(m.group(1), new String[] {m.group(2), m.group(3), m.group(4), m.group(5)});
        }

        assertEquals(ATTENDUS.keySet(), trouves.keySet());
        ATTENDUS.forEach((email, attendu) -> {
            String[] ligne = trouves.get(email);
            assertEquals(attendu.nom(), ligne[1], email);
            assertEquals(attendu.prenom(), ligne[2], email);
            assertEquals(attendu.role(), ligne[3], email);
        });
    }

    @Test
    void chaqueHashEstUnBcryptDeCoutDixQuiCorrespondAuMotDePasseDuTableau() {
        Matcher m = LIGNE.matcher(script);
        int verifies = 0;
        while (m.find()) {
            String email = m.group(1);
            String hash = m.group(2);

            assertEquals(60, hash.length(), email);
            assertTrue(hash.startsWith("$2a$10$"), email);
            assertTrue(BCrypt.checkpw(ATTENDUS.get(email).motDePasse(), hash), email);
            verifies++;
        }
        assertEquals(ATTENDUS.size(), verifies);
    }

    @Test
    void lesComptesDeMemeMotDePasseOntDesHashDifferents() {
        Matcher m = LIGNE.matcher(script);
        Map<String, String> hashs = new LinkedHashMap<>();
        while (m.find()) {
            hashs.put(m.group(1), m.group(2));
        }

        assertEquals(ATTENDUS.size(), hashs.values().stream().distinct().count());
    }

    @Test
    void aucunMotDePasseNEstEcritEnClairDansLeScript() {
        ATTENDUS.values().stream().map(Compte::motDePasse).distinct()
                .forEach(motDePasse -> assertFalse(script.contains(motDePasse), motDePasse));
    }

    @Test
    void lEnTeteRenvoieAuReadme() {
        assertTrue(script.startsWith(
                "-- Données de démonstration — mots de passe documentés dans le README."));
    }

    @Test
    void lesNumerosClientsViennentDeLaSequenceEtLesLiensPassentParLEmail() {
        assertEquals(3, script.split("nextval\\('seq_numero_client'\\)", -1).length - 1);
        assertFalse(script.matches("(?s).*'CLI-0\\d+'.*"), "numéro client écrit en dur");
        assertFalse(script.matches("(?s).*utilisateur_id\\s*\\)?\\s*VALUES\\s*\\(\\s*\\d+.*"),
                "identifiant utilisateur écrit en dur");
    }
}
