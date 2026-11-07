package com.assurflow.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.assurflow.model.Role;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class AccueilsTest {

    @Test
    void chaqueRoleAUneAccueilDansSonEspace() {
        assertEquals("/client/accueil", Accueils.cheminAccueil(Role.CLIENT));
        assertEquals("/agent/accueil", Accueils.cheminAccueil(Role.AGENT));
        assertEquals("/admin/accueil", Accueils.cheminAccueil(Role.ADMIN));
    }

    @Test
    void laPageDemandeeAvantLaConnexionEstRetrouvee() {
        assertEquals("/client/contrats?page=2",
                Accueils.destinationApresConnexion("/client/contrats?page=2", Role.CLIENT));
    }

    @Test
    void sansPageMemoriseeOnVaALAccueilDuRole() {
        assertEquals("/agent/accueil", Accueils.destinationApresConnexion(null, Role.AGENT));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {
            "", "client/contrats", "https://autre-site.fr/", "//autre-site.fr/", "/\\autre-site.fr",
            "/client/accueil\r\nSet-Cookie: a=b"})
    void uneDestinationQuiNEstPasUnCheminDeLApplicationEstIgnoree(String memorise) {
        assertEquals("/admin/accueil", Accueils.destinationApresConnexion(memorise, Role.ADMIN));
    }
}
