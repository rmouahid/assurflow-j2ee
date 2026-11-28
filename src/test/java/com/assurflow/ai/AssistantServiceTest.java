package com.assurflow.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.assurflow.dao.MessageIADao;
import com.assurflow.model.Client;
import com.assurflow.model.MessageIA;
import com.assurflow.model.RoleMessage;
import com.assurflow.service.RegleMetierException;
import com.assurflow.util.JpaUtil;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityTransaction;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class AssistantServiceTest {

    private static final Long CLIENT = 42L;
    private static final LocalDateTime MAINTENANT = LocalDateTime.of(2026, 11, 28, 15, 0);

    private final MessageIADao messageDao = mock(MessageIADao.class);
    private final OutilsAssistant outils = mock(OutilsAssistant.class);
    private final EntityManager em = mock(EntityManager.class);
    private final Client client = new Client();
    private final LlmFactice llm = new LlmFactice();
    private final List<Long> clientsDesOutils = new ArrayList<>();
    private AssistantService service;

    @BeforeEach
    void preparer() {
        when(em.getTransaction()).thenReturn(mock(EntityTransaction.class));
        when(em.getReference(Client.class, CLIENT)).thenReturn(client);
        JpaUtil.bind(em);
        when(outils.definitions()).thenReturn(List.of(
                new OutilDefinition("mes_contrats", "Contrats du client", "{\"type\":\"object\"}")));
        Clock horloge = Clock.fixed(MAINTENANT.toInstant(ZoneOffset.UTC), ZoneId.of("UTC"));
        service = new AssistantService(llm, messageDao, clientId -> {
            clientsDesOutils.add(clientId);
            return outils;
        }, horloge);
    }

    @AfterEach
    void delier() {
        JpaUtil.unbind();
    }

    @Test
    void reponseDirecteEnregistreLaQuestionPuisLaReponse() {
        llm.repondra(new LlmReponse("Bonjour, je peux vous aider.", List.of()));

        assertEquals("Bonjour, je peux vous aider.", service.repondre(CLIENT, "  Bonjour  "));

        Appel appel = llm.appels.get(0);
        assertTrue(appel.consigne().contains("assistant de l'espace client d'AssurFlow"));
        assertEquals(List.of(LlmMessage.utilisateur("Bonjour")), appel.messages());
        assertEquals(outils.definitions(), appel.outils());
        List<MessageIA> enregistres = enregistres(2);
        assertMessage(enregistres.get(0), RoleMessage.UTILISATEUR, "Bonjour");
        assertMessage(enregistres.get(1), RoleMessage.ASSISTANT, "Bonjour, je peux vous aider.");
        assertEquals(MAINTENANT, enregistres.get(0).getDateCreation());
        assertEquals(List.of(CLIENT), clientsDesOutils);
    }

    @Test
    void appelDOutilPuisReponseRenvoieLeResultatAuModele() {
        AppelOutil appelOutil = new AppelOutil("appel-1", "mes_contrats", "{\"statut\":\"ACTIF\"}");
        when(outils.executer(appelOutil)).thenReturn("[{\"numero\":\"CTR-2026-000001\"}]");
        llm.repondra(new LlmReponse(null, List.of(appelOutil)));
        llm.repondra(new LlmReponse("Vous avez un contrat actif : CTR-2026-000001.", List.of()));

        assertEquals("Vous avez un contrat actif : CTR-2026-000001.",
                service.repondre(CLIENT, "Quels sont mes contrats actifs ?"));

        assertEquals(2, llm.appels.size());
        assertEquals(List.of(
                LlmMessage.utilisateur("Quels sont mes contrats actifs ?"),
                LlmMessage.assistant(null, List.of(appelOutil)),
                LlmMessage.resultatOutil("appel-1", "[{\"numero\":\"CTR-2026-000001\"}]")
        ), llm.appels.get(1).messages());
        verify(outils).executer(appelOutil);
        enregistres(2);
    }

    @Test
    void leContexteReprendLesNeufDerniersMessagesAvantLaQuestion() {
        when(messageDao.findDerniers(CLIENT, 9)).thenReturn(List.of(
                message(RoleMessage.UTILISATEUR, "Mes contrats ?"),
                message(RoleMessage.ASSISTANT, "Vous avez un contrat auto.")));
        llm.repondra(new LlmReponse("Il couvre le vol.", List.of()));

        service.repondre(CLIENT, "Couvre-t-il le vol ?");

        assertEquals(List.of(
                LlmMessage.utilisateur("Mes contrats ?"),
                LlmMessage.assistant("Vous avez un contrat auto.", List.of()),
                LlmMessage.utilisateur("Couvre-t-il le vol ?")
        ), llm.appels.get(0).messages());
        verify(messageDao).findDerniers(CLIENT, AssistantService.MESSAGES_CONTEXTE - 1);
    }

    @Test
    void laVingtEtUniemeQuestionDeLHeureEstRefuseeSansAppelerLeModele() {
        when(messageDao.countDepuis(CLIENT, MAINTENANT.minusHours(1))).thenReturn(20L);

        RegleMetierException e = assertThrows(RegleMetierException.class,
                () -> service.repondre(CLIENT, "Encore une question"));

        assertEquals(AssistantService.LIMITE_ATTEINTE, e.getMessage());
        assertTrue(llm.appels.isEmpty());
        verify(messageDao, never()).save(any());
    }

    @Test
    void laVingtiemeQuestionDeLHeureEstAcceptee() {
        when(messageDao.countDepuis(CLIENT, MAINTENANT.minusHours(1))).thenReturn(19L);
        llm.repondra(new LlmReponse("D'accord.", List.of()));

        assertEquals("D'accord.", service.repondre(CLIENT, "Dernière question"));
    }

    @Test
    void laBoucleDOutilsSArreteApresCinqTours() {
        AppelOutil appelOutil = new AppelOutil("appel", "mes_contrats", "{}");
        when(outils.executer(appelOutil)).thenReturn("[]");
        IntStream.range(0, 10).forEach(i -> llm.repondra(new LlmReponse(null, List.of(appelOutil))));

        assertEquals(AssistantService.SANS_REPONSE, service.repondre(CLIENT, "Boucle ?"));

        assertEquals(1 + AssistantService.TOURS_OUTILS_MAX, llm.appels.size());
        verify(outils, times(AssistantService.TOURS_OUTILS_MAX)).executer(appelOutil);
        enregistres(2);
    }

    @Test
    void questionVideOuTropLongueEstRefusee() {
        assertEquals(AssistantService.QUESTION_VIDE, assertThrows(RegleMetierException.class,
                () -> service.repondre(CLIENT, "   ")).getMessage());
        assertEquals(AssistantService.QUESTION_VIDE, assertThrows(RegleMetierException.class,
                () -> service.repondre(CLIENT, null)).getMessage());
        assertEquals(AssistantService.QUESTION_TROP_LONGUE, assertThrows(RegleMetierException.class,
                () -> service.repondre(CLIENT, "a".repeat(1001))).getMessage());

        llm.repondra(new LlmReponse("Lu.", List.of()));
        assertEquals("Lu.", service.repondre(CLIENT, "a".repeat(1000)));
        assertEquals(1, llm.appels.size());
    }

    @Test
    void assistantIndisponibleNEnregistreRien() {
        AssistantService sansCle = new AssistantService(new LlmNonConfigure(), messageDao, id -> outils,
                Clock.systemUTC());

        LlmIndisponibleException e = assertThrows(LlmIndisponibleException.class,
                () -> sansCle.repondre(CLIENT, "Bonjour"));

        assertEquals("L'assistant n'est pas configuré.", e.getMessage());
        verify(messageDao, never()).save(any());
    }

    @Test
    void historiqueEtConfiguration() {
        List<MessageIA> messages = List.of(message(RoleMessage.UTILISATEUR, "Bonjour"));
        when(messageDao.findDerniers(CLIENT, 50)).thenReturn(messages);

        assertEquals(messages, service.historique(CLIENT));
        assertTrue(service.estConfigure());
        assertFalse(new AssistantService(new LlmNonConfigure(), messageDao, id -> outils, Clock.systemUTC())
                .estConfigure());
    }

    @Test
    void laConsigneCouvreLaDeclarationEtInterditDInventer() {
        String consigne = AssistantService.consigneSysteme();

        assertTrue(consigne.contains("Déclarer un sinistre"));
        assertTrue(consigne.contains("N'invente jamais"));
        assertTrue(consigne.contains("en français"));
    }

    private List<MessageIA> enregistres(int nombre) {
        ArgumentCaptor<MessageIA> captor = ArgumentCaptor.forClass(MessageIA.class);
        verify(messageDao, times(nombre)).save(captor.capture());
        captor.getAllValues().forEach(m -> assertSame(client, m.getClient()));
        return captor.getAllValues();
    }

    private static void assertMessage(MessageIA message, RoleMessage role, String contenu) {
        assertEquals(role, message.getRole());
        assertEquals(contenu, message.getContenu());
    }

    private static MessageIA message(RoleMessage role, String contenu) {
        MessageIA message = new MessageIA();
        message.setRole(role);
        message.setContenu(contenu);
        return message;
    }

    private record Appel(String consigne, List<LlmMessage> messages, List<OutilDefinition> outils) {
    }

    /** Modèle factice : renvoie les réponses prévues dans l'ordre et garde une copie de chaque appel. */
    private static final class LlmFactice implements LlmClient {

        private final Deque<LlmReponse> reponses = new ArrayDeque<>();
        private final List<Appel> appels = new ArrayList<>();

        void repondra(LlmReponse reponse) {
            reponses.add(reponse);
        }

        @Override
        public LlmReponse envoyer(String consigneSysteme, List<LlmMessage> messages, List<OutilDefinition> outils) {
            appels.add(new Appel(consigneSysteme, List.copyOf(messages), outils));
            return reponses.remove();
        }
    }
}
