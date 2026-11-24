package com.assurflow.util;

import com.assurflow.service.ContratService;
import jakarta.persistence.EntityManager;
import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import jakarta.servlet.annotation.WebListener;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Expiration automatique des contrats échus (conception 7.2) : au démarrage de
 * l'application, puis toutes les 24 h à 2 h du matin, sur un seul thread.
 *
 * <p>La tâche n'a pas de requête HTTP : elle ouvre et ferme son propre
 * {@code EntityManager}. L'ordre de démarrage des {@code @WebListener} n'étant pas
 * garanti, elle attend qu'{@link AppStartupListener} ait appliqué les migrations et
 * démarré Hibernate ({@link JpaUtil#emf()}) avant de toucher à la base.
 *
 * <p>À l'arrêt de Tomcat, {@link #contextDestroyed} arrête proprement le thread, pour
 * qu'aucun thread de l'application ne reste actif (pas d'avertissement de fuite).
 */
@WebListener
public class ExpirationListener implements ServletContextListener {

    private static final Logger LOG = LoggerFactory.getLogger(ExpirationListener.class);

    /** Heure de l'exécution quotidienne. */
    static final LocalTime HEURE_QUOTIDIENNE = LocalTime.of(2, 0);
    /** Attente entre deux essais tant qu'Hibernate n'est pas démarré, et nombre d'essais maximum. */
    static final long ATTENTE_DEMARRAGE_SECONDES = 5;
    static final int ESSAIS_DEMARRAGE = 24;

    private ScheduledExecutorService planificateur;

    @Override
    public void contextInitialized(ServletContextEvent sce) {
        planificateur = Executors.newSingleThreadScheduledExecutor(tache -> {
            Thread thread = new Thread(tache, "assurflow-expiration-contrats");
            thread.setDaemon(true);
            return thread;
        });
        planificateur.execute(() -> premiereExecution(1));
        long delai = delaiJusqua(LocalDateTime.now(), HEURE_QUOTIDIENNE).toMillis();
        planificateur.scheduleAtFixedRate(this::expirer, delai, TimeUnit.DAYS.toMillis(1), TimeUnit.MILLISECONDS);
        LOG.info("Expiration automatique des contrats planifiée chaque jour à {}", HEURE_QUOTIDIENNE);
    }

    @Override
    public void contextDestroyed(ServletContextEvent sce) {
        if (planificateur == null) {
            return;
        }
        planificateur.shutdownNow();
        try {
            if (!planificateur.awaitTermination(10, TimeUnit.SECONDS)) {
                LOG.warn("La tâche d'expiration des contrats ne s'est pas arrêtée à temps");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Exécution au démarrage : attend qu'Hibernate soit prêt, puis expire les contrats. */
    private void premiereExecution(int essai) {
        if (!hibernateDemarre()) {
            if (essai < ESSAIS_DEMARRAGE && !planificateur.isShutdown()) {
                planificateur.schedule(() -> premiereExecution(essai + 1),
                        ATTENTE_DEMARRAGE_SECONDES, TimeUnit.SECONDS);
            } else {
                LOG.warn("Expiration au démarrage abandonnée : Hibernate n'est pas démarré");
            }
            return;
        }
        expirer();
    }

    /**
     * Expire les contrats échus avec son propre {@code EntityManager}. Toute erreur est
     * journalisée et absorbée : sinon le planificateur annulerait les exécutions suivantes.
     */
    void expirer() {
        EntityManager em;
        try {
            em = JpaUtil.emf().createEntityManager();
        } catch (IllegalStateException e) {
            LOG.warn("Expiration des contrats ignorée : Hibernate n'est pas démarré");
            return;
        }
        JpaUtil.bind(em);
        try {
            int expires = new ContratService().expirerContratsEchus(LocalDate.now());
            LOG.info("Expiration automatique : {} contrat(s) expiré(s)", expires);
        } catch (RuntimeException e) {
            LOG.error("Échec de l'expiration automatique des contrats", e);
        } finally {
            try {
                if (em.getTransaction().isActive()) {
                    em.getTransaction().rollback();
                }
            } finally {
                em.close();
                JpaUtil.unbind();
            }
        }
    }

    private static boolean hibernateDemarre() {
        try {
            JpaUtil.emf();
            return true;
        } catch (IllegalStateException e) {
            return false;
        }
    }

    /**
     * Durée entre {@code maintenant} et la prochaine occurrence de {@code heure} : plus tard
     * aujourd'hui, ou demain si l'heure est passée (ou est exactement maintenant).
     */
    static Duration delaiJusqua(LocalDateTime maintenant, LocalTime heure) {
        LocalDateTime prochaine = maintenant.toLocalDate().atTime(heure);
        if (!prochaine.isAfter(maintenant)) {
            prochaine = prochaine.plusDays(1);
        }
        return Duration.between(maintenant, prochaine);
    }
}
