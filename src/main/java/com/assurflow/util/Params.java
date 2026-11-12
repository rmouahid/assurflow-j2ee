package com.assurflow.util;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.regex.Pattern;

/**
 * Lecture sûre des paramètres de requête. Chaque méthode renvoie {@code null}
 * si la valeur est absente, vide ou invalide, et ne lève jamais d'exception :
 * c'est au validateur de décider si {@code null} est une erreur.
 */
public final class Params {

    /**
     * Plus grand numéro de page accepté. Au-delà, le décalage de la requête
     * ({@code page * taille}) pourrait dépasser la taille d'un entier et faire échouer la liste.
     */
    public static final int PAGE_MAX = 1_000_000;

    /** Nombre décimal avec point ou virgule, deux décimales au plus. */
    private static final Pattern MONTANT = Pattern.compile("-?\\d+([.,]\\d{1,2})?");

    private Params() {
    }

    /** Texte sans espaces autour ; vide devient {@code null}. */
    public static String texte(String brut) {
        if (brut == null) {
            return null;
        }
        String texte = brut.trim();
        return texte.isEmpty() ? null : texte;
    }

    /** Entier, par exemple un identifiant ({@code "12"}). */
    public static Long entier(String brut) {
        String texte = texte(brut);
        if (texte == null) {
            return null;
        }
        try {
            return Long.valueOf(texte);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Numéro de page d'une liste, à partir de 0 ({@code ?page=2} est la troisième page).
     * Renvoie 0 si la valeur est absente, négative ou invalide, et au plus {@link #PAGE_MAX}.
     */
    public static int page(String brut) {
        Long numero = entier(brut);
        if (numero == null || numero < 0) {
            return 0;
        }
        return (int) Math.min(numero, PAGE_MAX);
    }

    /**
     * Montant en euros : accepte {@code 12.50} et {@code 12,50}, deux décimales
     * au plus ; le résultat a toujours une échelle de 2 ({@code 12} → {@code 12.00}).
     */
    public static BigDecimal montant(String brut) {
        String texte = texte(brut);
        if (texte == null || !MONTANT.matcher(texte).matches()) {
            return null;
        }
        return new BigDecimal(texte.replace(',', '.')).setScale(2);
    }

    /** Date au format {@code yyyy-MM-dd}, celui d'un {@code <input type="date">}. */
    public static LocalDate date(String brut) {
        String texte = texte(brut);
        if (texte == null) {
            return null;
        }
        try {
            return LocalDate.parse(texte);
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
