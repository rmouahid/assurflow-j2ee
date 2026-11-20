package com.assurflow.ai;

import com.assurflow.util.AppConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Choisit l'implémentation de {@link LlmClient} selon la configuration.
 */
public final class LlmClients {

    private static final Logger LOG = LoggerFactory.getLogger(LlmClients.class);

    private LlmClients() {
    }

    /**
     * {@link ChatCompletionsClient} si {@code AI_API_KEY} et {@code AI_MODEL} sont définies,
     * sinon {@link LlmNonConfigure} : sans clé, l'application démarre et fonctionne, seul
     * l'assistant répond « non configuré ».
     */
    public static LlmClient depuisConfiguration() {
        return depuis(AppConfig.get(AppConfig.AI_API_KEY), AppConfig.get(AppConfig.AI_MODEL),
                AppConfig.get(AppConfig.AI_BASE_URL));
    }

    static LlmClient depuis(String cle, String modele, String urlDeBase) {
        if (estVide(cle) || estVide(modele) || estVide(urlDeBase)) {
            LOG.info("Assistant IA non configuré (AI_API_KEY ou AI_MODEL absente)");
            return new LlmNonConfigure();
        }
        // ni la clé ni une partie de la clé dans le journal
        LOG.info("Assistant IA : modèle {} via {}", modele, urlDeBase);
        return new ChatCompletionsClient(urlDeBase.trim(), cle.trim(), modele.trim());
    }

    private static boolean estVide(String valeur) {
        return valeur == null || valeur.isBlank();
    }
}
