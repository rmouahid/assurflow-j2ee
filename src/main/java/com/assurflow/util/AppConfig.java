package com.assurflow.util;

import java.util.Map;

/**
 * Configuration de l'application, lue dans les variables d'environnement.
 *
 * <p>Ordre de lecture : variable d'environnement, puis propriété système
 * ({@code -DDB_URL=…}), puis valeur par défaut. Une valeur vide compte comme
 * absente. Les valeurs par défaut sont celles de {@code .env.example}.
 */
public final class AppConfig {

    public static final String DB_URL = "DB_URL";
    public static final String DB_USER = "DB_USER";
    public static final String DB_PASSWORD = "DB_PASSWORD";
    public static final String AI_API_KEY = "AI_API_KEY";
    public static final String AI_MODEL = "AI_MODEL";
    /** Adresse de l'API « Chat Completions » du fournisseur d'IA (Groq par défaut). */
    public static final String AI_BASE_URL = "AI_BASE_URL";
    public static final String UPLOAD_DIR = "UPLOAD_DIR";

    private static final Map<String, String> DEFAUTS = Map.of(
            DB_URL, "jdbc:postgresql://localhost:5432/assurflow",
            DB_USER, "assurflow",
            DB_PASSWORD, "assurflow",
            AI_API_KEY, "",
            AI_MODEL, "llama-3.3-70b-versatile",
            AI_BASE_URL, "https://api.groq.com/openai/v1",
            UPLOAD_DIR, "./uploads");

    private AppConfig() {
    }

    /**
     * Renvoie la valeur de {@code cle}, ou {@code defaut} si elle n'est définie
     * ni dans l'environnement ni en propriété système.
     */
    public static String get(String cle, String defaut) {
        String valeur = System.getenv(cle);
        if (estVide(valeur)) {
            valeur = System.getProperty(cle);
        }
        return estVide(valeur) ? defaut : valeur;
    }

    /**
     * Renvoie la valeur de {@code cle}, ou sa valeur par défaut de {@code .env.example}.
     */
    public static String get(String cle) {
        return get(cle, DEFAUTS.getOrDefault(cle, ""));
    }

    private static boolean estVide(String valeur) {
        return valeur == null || valeur.isBlank();
    }
}
