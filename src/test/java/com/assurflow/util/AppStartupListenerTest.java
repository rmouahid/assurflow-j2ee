package com.assurflow.util;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AppStartupListenerTest {

    @TempDir
    Path racine;

    @AfterEach
    void nettoyer() {
        System.clearProperty(AppConfig.UPLOAD_DIR);
    }

    @Test
    void creeLeDossierDeDepotQuiNExistePas() {
        Path dossier = racine.resolve("depot/pieces");
        System.setProperty(AppConfig.UPLOAD_DIR, dossier.toString());

        AppStartupListener.creerDossierDepot();

        assertTrue(Files.isDirectory(dossier));
    }
}
