package com.assurflow.filter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.assurflow.model.Role;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class ControleAccesTest {

    @ParameterizedTest(name = "{0} sur {1} -> {2}")
    @CsvSource({
            "CLIENT, /client/accueil,   true",
            "CLIENT, /agent/accueil,    false",
            "CLIENT, /admin/accueil,    false",
            "AGENT,  /client/accueil,   false",
            "AGENT,  /agent/accueil,    true",
            "AGENT,  /admin/accueil,    false",
            "ADMIN,  /client/accueil,   false",
            "ADMIN,  /agent/accueil,    true",
            "ADMIN,  /admin/accueil,    true",
            "CLIENT, /agent/contrats/3, false",
            "ADMIN,  /agent/contrats/3, true",
            "ADMIN,  /admin/utilisateurs, true",
            "AGENT,  /admin/utilisateurs, false",
            "AGENT,  /admin/statistiques, false",
            "ADMIN,  /admin/statistiques, true"
    })
    void chaqueRoleNAccedeQuASonEspace(Role role, String chemin, boolean attendu) {
        assertEquals(attendu, ControleAcces.autorise(chemin, role));
    }

    @ParameterizedTest
    @EnumSource(Role.class)
    void lesCheminsPublicsSontOuvertsATousLesRoles(Role role) {
        for (String chemin : new String[] {"/", "/connexion", "/inscription", "/deconnexion", "/assets/css/app.css"}) {
            assertTrue(ControleAcces.autorise(chemin, role), chemin + " pour " + role);
        }
    }

    @ParameterizedTest(name = "{0} sur {1} (sans barre finale) -> {2}")
    @CsvSource({
            "CLIENT, /client, true",
            "AGENT,  /client, false",
            "ADMIN,  /client, false",
            "CLIENT, /agent,  false",
            "AGENT,  /agent,  true",
            "ADMIN,  /agent,  true",
            "CLIENT, /admin,  false",
            "AGENT,  /admin,  false",
            "ADMIN,  /admin,  true"
    })
    void lEspaceLuiMemeSansBarreFinaleEstProtegeAussi(Role role, String espace, boolean attendu) {
        assertEquals(attendu, ControleAcces.autorise(espace, role));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/clientele", "/agents-immobiliers", "/administration", "/mon/client/page"})
    void unCheminQuiNeFaitQueRessemblerAUnEspaceResteLibre(String chemin) {
        assertTrue(ControleAcces.autorise(chemin, Role.CLIENT));
    }

    @Test
    void unCheminAbsentNEstJamaisAutorise() {
        assertFalse(ControleAcces.autorise(null, Role.ADMIN));
    }
}
