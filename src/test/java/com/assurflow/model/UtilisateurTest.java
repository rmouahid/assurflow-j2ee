package com.assurflow.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class UtilisateurTest {

    @Test
    void unNouvelUtilisateurEstActifEtDateAuPersist() {
        Utilisateur u = new Utilisateur();
        assertTrue(u.isActif());

        u.avantInsertion();

        assertNotNull(u.getDateCreation());
    }

    @Test
    void uneDateDeCreationFourniEstConservee() {
        Utilisateur u = new Utilisateur();
        LocalDateTime date = LocalDateTime.of(2026, 1, 15, 10, 0);
        u.setDateCreation(date);

        u.avantInsertion();

        assertEquals(date, u.getDateCreation());
    }
}
