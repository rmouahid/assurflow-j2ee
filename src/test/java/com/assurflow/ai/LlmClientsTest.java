package com.assurflow.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;

class LlmClientsTest {

    private static final String URL = "https://api.groq.com/openai/v1";

    @Test
    void sansCleLAssistantNEstPasConfigure() {
        assertInstanceOf(LlmNonConfigure.class, LlmClients.depuis(null, "llama-3.3-70b-versatile", URL));
        assertInstanceOf(LlmNonConfigure.class, LlmClients.depuis("  ", "llama-3.3-70b-versatile", URL));
    }

    @Test
    void sansModeleOuSansAdresseLAssistantNEstPasConfigure() {
        assertInstanceOf(LlmNonConfigure.class, LlmClients.depuis("cle", "", URL));
        assertInstanceOf(LlmNonConfigure.class, LlmClients.depuis("cle", "modele", null));
    }

    @Test
    void avecCleEtModeleOnAppelleLeFournisseur() {
        assertInstanceOf(ChatCompletionsClient.class, LlmClients.depuis("cle", "llama-3.3-70b-versatile", URL));
    }

    @Test
    void laConfigurationParDefautSansCleDonneLeRepli() {
        if (System.getenv("AI_API_KEY") == null && System.getProperty("AI_API_KEY") == null) {
            assertInstanceOf(LlmNonConfigure.class, LlmClients.depuisConfiguration());
        }
    }

    @Test
    void leRepliRefuseAvecUnMessageLisible() {
        LlmIndisponibleException e = assertThrows(LlmIndisponibleException.class,
                () -> new LlmNonConfigure().envoyer("consigne", List.of(LlmMessage.utilisateur("Bonjour")), List.of()));
        assertEquals("L'assistant n'est pas configuré.", e.getMessage());
    }
}
