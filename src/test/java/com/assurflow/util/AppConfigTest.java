package com.assurflow.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class AppConfigTest {

    private static final String CLE = "ASSURFLOW_TEST_CLE";

    @AfterEach
    void nettoyer() {
        System.clearProperty(CLE);
    }

    @Test
    void renvoieLeDefautQuandLaCleEstAbsente() {
        assertEquals("defaut", AppConfig.get(CLE, "defaut"));
    }

    @Test
    void litLaProprieteSysteme() {
        System.setProperty(CLE, "valeur");
        assertEquals("valeur", AppConfig.get(CLE, "defaut"));
    }

    @Test
    void uneValeurVideCompteCommeAbsente() {
        System.setProperty(CLE, "  ");
        assertEquals("defaut", AppConfig.get(CLE, "defaut"));
    }

    @Test
    void lesDefautsSontCeuxDeEnvExample() {
        if (System.getenv(AppConfig.UPLOAD_DIR) == null && System.getProperty(AppConfig.UPLOAD_DIR) == null) {
            assertEquals("./uploads", AppConfig.get(AppConfig.UPLOAD_DIR));
        }
    }
}
