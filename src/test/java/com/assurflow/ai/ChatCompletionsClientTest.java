package com.assurflow.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

/** Sérialisation, lecture et erreurs du client « Chat Completions », sans aucun appel réseau. */
class ChatCompletionsClientTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String CLE = "gsk_cle-secrete-123";
    private static final OutilDefinition MES_CONTRATS = new OutilDefinition("mes_contrats",
            "Contrats du client connecté.",
            "{\"type\":\"object\",\"properties\":{\"statut\":{\"type\":\"string\"}},\"required\":[]}");

    private final HttpClient http = mock(HttpClient.class);
    private final ChatCompletionsClient client =
            new ChatCompletionsClient("https://api.groq.com/openai/v1/", CLE, "llama-3.3-70b-versatile", http);

    @Test
    void laRequeteContientLaConsigneLaConversationEtLesOutils() throws IOException {
        AppelOutil appel = new AppelOutil("call_1", "mes_contrats", "{\"statut\":\"ACTIF\"}");
        List<LlmMessage> messages = List.of(
                LlmMessage.utilisateur("Quels sont mes contrats actifs ?"),
                LlmMessage.assistant(null, List.of(appel)),
                LlmMessage.resultatOutil("call_1", "[{\"numero\":\"CTR-2026-000001\"}]"));

        JsonNode corps = JSON.readTree(ChatCompletionsClient.corpsRequete(
                "llama-3.3-70b-versatile", "Tu es l'assistant d'AssurFlow.", messages, List.of(MES_CONTRATS)));

        assertEquals("llama-3.3-70b-versatile", corps.get("model").asText());
        JsonNode liste = corps.get("messages");
        assertEquals(4, liste.size());
        assertEquals("system", liste.get(0).get("role").asText());
        assertEquals("Tu es l'assistant d'AssurFlow.", liste.get(0).get("content").asText());
        assertEquals("user", liste.get(1).get("role").asText());
        assertEquals("assistant", liste.get(2).get("role").asText());
        assertTrue(liste.get(2).get("content").isNull());
        JsonNode appelJson = liste.get(2).get("tool_calls").get(0);
        assertEquals("call_1", appelJson.get("id").asText());
        assertEquals("function", appelJson.get("type").asText());
        assertEquals("mes_contrats", appelJson.get("function").get("name").asText());
        assertEquals("{\"statut\":\"ACTIF\"}", appelJson.get("function").get("arguments").asText());
        assertEquals("tool", liste.get(3).get("role").asText());
        assertEquals("call_1", liste.get(3).get("tool_call_id").asText());

        JsonNode outil = corps.get("tools").get(0);
        assertEquals("function", outil.get("type").asText());
        assertEquals("mes_contrats", outil.get("function").get("name").asText());
        // le schéma est envoyé comme objet JSON, pas comme chaîne
        assertEquals("string", outil.get("function").get("parameters").get("properties").get("statut")
                .get("type").asText());
    }

    @Test
    void sansOutilLaRequeteNAPasDeChampTools() throws IOException {
        JsonNode corps = JSON.readTree(ChatCompletionsClient.corpsRequete(
                "m", "consigne", List.of(LlmMessage.utilisateur("Bonjour")), List.of()));
        assertFalse(corps.has("tools"));
    }

    @Test
    void lesCaracteresSpeciauxSontEchappes() throws IOException {
        String question = "Mon \"contrat\" \\ auto\nvol ?";
        JsonNode corps = JSON.readTree(ChatCompletionsClient.corpsRequete(
                "m", null, List.of(LlmMessage.utilisateur(question)), List.of()));
        assertEquals(1, corps.get("messages").size());
        assertEquals(question, corps.get("messages").get(0).get("content").asText());
    }

    @Test
    void uneReponseTexteEstLue() {
        LlmReponse r = ChatCompletionsClient.lireReponse(
                "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"Vous avez 2 contrats.\"}}]}");
        assertEquals("Vous avez 2 contrats.", r.texte());
        assertFalse(r.demandeDesOutils());
    }

    @Test
    void desAppelsDOutilsSontLus() {
        LlmReponse r = ChatCompletionsClient.lireReponse("{\"choices\":[{\"message\":{\"content\":null,"
                + "\"tool_calls\":[{\"id\":\"call_9\",\"type\":\"function\",\"function\":{\"name\":\"mes_sinistres\","
                + "\"arguments\":\"{}\"}},{\"id\":\"call_10\",\"function\":{\"name\":\"pieces_requises\","
                + "\"arguments\":{\"typeSinistre\":\"VOL\"}}}]}}]}");
        assertNull(r.texte());
        assertEquals(List.of(new AppelOutil("call_9", "mes_sinistres", "{}"),
                new AppelOutil("call_10", "pieces_requises", "{\"typeSinistre\":\"VOL\"}")), r.appels());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "pas du json", "{}", "{\"choices\":[]}",
            "{\"choices\":[{\"message\":{\"content\":\"\"}}]}"})
    void uneReponseIllisibleDonneUneErreurLisible(String corps) {
        LlmIndisponibleException e = assertThrows(LlmIndisponibleException.class,
                () -> ChatCompletionsClient.lireReponse(corps));
        assertEquals(ChatCompletionsClient.REPONSE_ILLISIBLE, e.getMessage());
    }

    @Test
    void lesStatutsDErreurDonnentDesMessagesLisibles() {
        ChatCompletionsClient.verifierStatut(200, "h");
        assertEquals(ChatCompletionsClient.CLE_REFUSEE, message(401));
        assertEquals(ChatCompletionsClient.CLE_REFUSEE, message(403));
        assertEquals(ChatCompletionsClient.TROP_DE_DEMANDES, message(429));
        assertEquals(ChatCompletionsClient.INJOIGNABLE, message(500));
        assertEquals(ChatCompletionsClient.INJOIGNABLE, message(404));
    }

    @Test
    @SuppressWarnings("unchecked")
    void envoyerPosteSurChatCompletionsAvecLaCleEnEnTeteSeulement() throws Exception {
        HttpResponse<String> reponse = mock(HttpResponse.class);
        when(reponse.statusCode()).thenReturn(200);
        when(reponse.body()).thenReturn("{\"choices\":[{\"message\":{\"content\":\"Bonjour !\"}}]}");
        ArgumentCaptor<HttpRequest> requete = ArgumentCaptor.forClass(HttpRequest.class);
        when(http.send(requete.capture(), any(HttpResponse.BodyHandler.class))).thenReturn(reponse);

        LlmReponse r = client.envoyer("consigne", List.of(LlmMessage.utilisateur("Bonjour")), List.of());

        assertEquals("Bonjour !", r.texte());
        HttpRequest envoyee = requete.getValue();
        assertEquals("https://api.groq.com/openai/v1/chat/completions", envoyee.uri().toString());
        assertEquals("POST", envoyee.method());
        assertEquals("Bearer " + CLE, envoyee.headers().firstValue("Authorization").orElseThrow());
        assertEquals(ChatCompletionsClient.DELAI, envoyee.timeout().orElseThrow());
        assertFalse(envoyee.uri().toString().contains(CLE));
    }

    @Test
    @SuppressWarnings("unchecked")
    void uneErreurHttpNeMontreJamaisLaCle() throws Exception {
        HttpResponse<String> reponse = mock(HttpResponse.class);
        when(reponse.statusCode()).thenReturn(401);
        when(reponse.body()).thenReturn("{\"error\":\"Invalid API Key " + CLE + "\"}");
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(reponse);

        LlmIndisponibleException e = assertThrows(LlmIndisponibleException.class,
                () -> client.envoyer("c", List.of(LlmMessage.utilisateur("q")), List.of()));
        assertEquals(ChatCompletionsClient.CLE_REFUSEE, e.getMessage());
        assertFalse(e.getMessage().contains(CLE));
    }

    @Test
    @SuppressWarnings("unchecked")
    void unDelaiDepasseOuUnReseauCoupeDonnentUneErreurLisible() throws Exception {
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenThrow(new HttpTimeoutException("timeout"))
                .thenThrow(new IOException("connexion refusée"));

        assertEquals(ChatCompletionsClient.DELAI_DEPASSE, assertThrows(LlmIndisponibleException.class,
                () -> client.envoyer("c", List.of(LlmMessage.utilisateur("q")), List.of())).getMessage());
        assertEquals(ChatCompletionsClient.INJOIGNABLE, assertThrows(LlmIndisponibleException.class,
                () -> client.envoyer("c", List.of(LlmMessage.utilisateur("q")), List.of())).getMessage());
    }

    private static String message(int statut) {
        return assertThrows(LlmIndisponibleException.class,
                () -> ChatCompletionsClient.verifierStatut(statut, "h")).getMessage();
    }
}
