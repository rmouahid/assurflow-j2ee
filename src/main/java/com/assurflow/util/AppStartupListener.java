package com.assurflow.util;

import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import jakarta.servlet.annotation.WebListener;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Driver;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Collections;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.output.MigrateResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Au démarrage : applique les migrations Flyway, puis démarre Hibernate.
 * Si la base est injoignable, le démarrage échoue : Tomcat ne sert pas une
 * application à moitié démarrée.
 */
@WebListener
public class AppStartupListener implements ServletContextListener {

    private static final Logger LOG = LoggerFactory.getLogger(AppStartupListener.class);

    @Override
    public void contextInitialized(ServletContextEvent sce) {
        String url = AppConfig.get(AppConfig.DB_URL);
        try {
            MigrateResult resultat = Flyway.configure()
                    .dataSource(url, AppConfig.get(AppConfig.DB_USER), AppConfig.get(AppConfig.DB_PASSWORD))
                    .locations("classpath:db/migration")
                    .load()
                    .migrate();
            LOG.info("Migrations appliquées : {}", resultat.migrationsExecuted);
            JpaUtil.init();
            creerDossierDepot();
        } catch (RuntimeException e) {
            LOG.error("Démarrage impossible : base de données {} injoignable ou schéma invalide ({})",
                    url, e.getMessage());
            throw new IllegalStateException("Démarrage d'AssurFlow impossible, voir les logs", e);
        }
    }

    /**
     * Crée {@code UPLOAD_DIR} s'il n'existe pas. Un échec est signalé dans les logs sans arrêter
     * l'application : seul le dépôt de pièces en souffrirait.
     */
    static void creerDossierDepot() {
        Path dossier = Path.of(AppConfig.get(AppConfig.UPLOAD_DIR)).toAbsolutePath().normalize();
        try {
            Files.createDirectories(dossier);
            LOG.info("Dossier des pièces justificatives : {}", dossier);
        } catch (IOException | RuntimeException e) {
            LOG.error("Dossier des pièces justificatives {} impossible à créer ({})", dossier, e.getMessage());
        }
    }

    @Override
    public void contextDestroyed(ServletContextEvent sce) {
        JpaUtil.close();
        // Le pilote PostgreSQL est chargé par l'application : le désenregistrer
        // évite une fuite de mémoire à chaque redéploiement dans Tomcat.
        ClassLoader application = Thread.currentThread().getContextClassLoader();
        for (Driver pilote : Collections.list(DriverManager.getDrivers())) {
            if (pilote.getClass().getClassLoader() == application) {
                try {
                    DriverManager.deregisterDriver(pilote);
                } catch (SQLException e) {
                    LOG.warn("Pilote JDBC non désenregistré : {}", pilote, e);
                }
            }
        }
    }
}
