package com.assurflow.util;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Persistence;
import java.util.Map;

/**
 * Fabrique unique d'{@code EntityManager} de l'unité de persistance {@code assurflow},
 * et {@code EntityManager} de la requête en cours (lié par {@code EntityManagerFilter}).
 */
public final class JpaUtil {

    private static final String UNITE = "assurflow";

    private static EntityManagerFactory emf;

    private static final ThreadLocal<EntityManager> COURANT = new ThreadLocal<>();

    private JpaUtil() {
    }

    /**
     * Crée l'{@code EntityManagerFactory} avec la connexion lue dans {@link AppConfig}.
     */
    public static synchronized void init() {
        if (emf != null) {
            return;
        }
        emf = Persistence.createEntityManagerFactory(UNITE, Map.of(
                "jakarta.persistence.jdbc.url", AppConfig.get(AppConfig.DB_URL),
                "jakarta.persistence.jdbc.user", AppConfig.get(AppConfig.DB_USER),
                "jakarta.persistence.jdbc.password", AppConfig.get(AppConfig.DB_PASSWORD)));
    }

    /**
     * Renvoie la fabrique créée par {@link #init()}.
     */
    public static EntityManagerFactory emf() {
        if (emf == null) {
            throw new IllegalStateException("JpaUtil.init() n'a pas été appelé");
        }
        return emf;
    }

    /**
     * Lie {@code em} au thread de la requête en cours.
     */
    public static void bind(EntityManager em) {
        COURANT.set(em);
    }

    /**
     * Délie l'{@code EntityManager} du thread, en fin de requête.
     */
    public static void unbind() {
        COURANT.remove();
    }

    /**
     * Renvoie l'{@code EntityManager} de la requête en cours.
     *
     * @throws IllegalStateException hors d'une requête HTTP (aucun {@code EntityManager} lié)
     */
    public static EntityManager em() {
        EntityManager em = COURANT.get();
        if (em == null) {
            throw new IllegalStateException("Aucun EntityManager lié à la requête");
        }
        return em;
    }

    /**
     * Ferme la fabrique et son pool de connexions.
     */
    public static synchronized void close() {
        if (emf != null) {
            emf.close();
            emf = null;
        }
    }
}
