package com.assurflow.ai;

import com.assurflow.dao.MessageIADao;
import com.assurflow.model.Client;
import com.assurflow.model.MessageIA;
import com.assurflow.model.RoleMessage;
import com.assurflow.service.RegleMetierException;
import com.assurflow.util.Tx;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * Assistant du client (document de conception, section 8) : reçoit une question, laisse le
 * modèle appeler les outils de {@link OutilsAssistant} pour le client de la session, puis
 * enregistre la question et la réponse dans l'historique ({@link MessageIA}).
 *
 * <p>Coût maîtrisé : 20 questions par client et par heure, contexte limité aux 10 derniers
 * messages (question comprise), 5 tours d'outils au plus par question.
 */
public class AssistantService {

    public static final int LIMITE_PAR_HEURE = 20;
    public static final int MESSAGES_CONTEXTE = 10;
    public static final int TOURS_OUTILS_MAX = 5;
    public static final int QUESTION_MAX = 1000;
    /** Messages affichés sur la page de discussion. */
    public static final int HISTORIQUE_AFFICHE = 50;

    static final String LIMITE_ATTEINTE = "Vous avez atteint la limite de 20 messages par heure.";
    static final String QUESTION_VIDE = "Écrivez votre question.";
    static final String QUESTION_TROP_LONGUE = "La question ne doit pas dépasser 1000 caractères.";
    static final String SANS_REPONSE =
            "Je n'ai pas pu formuler de réponse. Pouvez-vous reformuler votre question ?";

    private static final String RESSOURCE_CONSIGNE = "/ai/consigne-systeme.txt";

    private final LlmClient llm;
    private final MessageIADao messageDao;
    private final Function<Long, OutilsAssistant> outilsDuClient;
    private final Clock horloge;
    private final String consigne;

    public AssistantService() {
        this(LlmClients.depuisConfiguration(), new MessageIADao(), OutilsAssistant::new, Clock.systemDefaultZone());
    }

    AssistantService(LlmClient llm, MessageIADao messageDao, Function<Long, OutilsAssistant> outilsDuClient,
                     Clock horloge) {
        this.llm = llm;
        this.messageDao = messageDao;
        this.outilsDuClient = outilsDuClient;
        this.horloge = horloge;
        this.consigne = consigneSysteme();
    }

    /** Faux quand {@code AI_API_KEY} ou {@code AI_MODEL} manque : la page l'annonce dès l'affichage. */
    public boolean estConfigure() {
        return !(llm instanceof LlmNonConfigure);
    }

    /** Les 50 derniers messages du client, du plus ancien au plus récent. */
    public List<MessageIA> historique(Long clientId) {
        return messageDao.findDerniers(Objects.requireNonNull(clientId), HISTORIQUE_AFFICHE);
    }

    /**
     * Répond à la question du client {@code clientId} et enregistre l'échange. Rien n'est
     * enregistré si la question est refusée ou si le modèle ne répond pas : une question
     * sans réponse ne reste pas dans l'historique et ne compte pas dans la limite.
     *
     * @param clientId client de la session, jamais une valeur venue de la requête
     * @return le texte de la réponse
     * @throws RegleMetierException     question vide, trop longue, ou limite horaire atteinte
     * @throws LlmIndisponibleException assistant non configuré ou fournisseur injoignable
     */
    public String repondre(Long clientId, String question) {
        Objects.requireNonNull(clientId);
        String texte = verifierQuestion(question);
        LocalDateTime posee = LocalDateTime.now(horloge);
        if (messageDao.countDepuis(clientId, posee.minusHours(1)) >= LIMITE_PAR_HEURE) {
            throw new RegleMetierException(LIMITE_ATTEINTE);
        }

        List<LlmMessage> conversation = new ArrayList<>();
        for (MessageIA message : messageDao.findDerniers(clientId, MESSAGES_CONTEXTE - 1)) {
            conversation.add(message.getRole() == RoleMessage.UTILISATEUR
                    ? LlmMessage.utilisateur(message.getContenu())
                    : LlmMessage.assistant(message.getContenu(), List.of()));
        }
        conversation.add(LlmMessage.utilisateur(texte));

        String reponse = dialoguer(outilsDuClient.apply(clientId), conversation);
        enregistrer(clientId, texte, posee, reponse);
        return reponse;
    }

    /** Envoie la conversation, exécute les outils demandés (5 tours au plus), renvoie le texte final. */
    private String dialoguer(OutilsAssistant outils, List<LlmMessage> conversation) {
        List<OutilDefinition> definitions = outils.definitions();
        LlmReponse reponse = llm.envoyer(consigne, conversation, definitions);
        int tours = 0;
        while (reponse.demandeDesOutils() && tours < TOURS_OUTILS_MAX) {
            tours++;
            conversation.add(LlmMessage.assistant(reponse.texte(), reponse.appels()));
            for (AppelOutil appel : reponse.appels()) {
                conversation.add(LlmMessage.resultatOutil(appel.id(), outils.executer(appel)));
            }
            reponse = llm.envoyer(consigne, conversation, definitions);
        }
        String texte = reponse.texte();
        return texte == null || texte.isBlank() ? SANS_REPONSE : texte.strip();
    }

    private void enregistrer(Long clientId, String question, LocalDateTime posee, String reponse) {
        Tx.run(em -> {
            Client client = em.getReference(Client.class, clientId);
            messageDao.save(message(client, RoleMessage.UTILISATEUR, question, posee));
            messageDao.save(message(client, RoleMessage.ASSISTANT, reponse, LocalDateTime.now(horloge)));
        });
    }

    private static MessageIA message(Client client, RoleMessage role, String contenu, LocalDateTime date) {
        MessageIA message = new MessageIA();
        message.setClient(client);
        message.setRole(role);
        message.setContenu(contenu);
        message.setDateCreation(date);
        return message;
    }

    /** Question sans espaces autour, de 1 à 1000 caractères. */
    static String verifierQuestion(String question) {
        String texte = question == null ? "" : question.strip();
        if (texte.isEmpty()) {
            throw new RegleMetierException(QUESTION_VIDE);
        }
        if (texte.length() > QUESTION_MAX) {
            throw new RegleMetierException(QUESTION_TROP_LONGUE);
        }
        return texte;
    }

    /** Consigne système, lue une fois dans {@code ai/consigne-systeme.txt}. */
    static String consigneSysteme() {
        try (InputStream flux = AssistantService.class.getResourceAsStream(RESSOURCE_CONSIGNE)) {
            if (flux == null) {
                throw new IllegalStateException("Ressource introuvable : " + RESSOURCE_CONSIGNE);
            }
            return new String(flux.readAllBytes(), StandardCharsets.UTF_8).strip();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
