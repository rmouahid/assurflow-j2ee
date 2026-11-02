package com.assurflow.util;

import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Persistence;
import java.util.Map;

/**
 * Fabrique unique d'{@code EntityManager} de l'unité de persistance {@code assurflow}.
 */
public final class JpaUtil {

    private static final String UNITE = "assurflow";

    private static EntityManagerFactory emf;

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
     * Ferme la fabrique et son pool de connexions.
     */
    public static synchronized void close() {
        if (emf != null) {
            emf.close();
            emf = null;
        }
    }
}
