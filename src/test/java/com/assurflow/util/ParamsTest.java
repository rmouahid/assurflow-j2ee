package com.assurflow.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class ParamsTest {

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   ", "\t"})
    void videOuAbsentDonneNullPartout(String brut) {
        assertNull(Params.texte(brut));
        assertNull(Params.entier(brut));
        assertNull(Params.montant(brut));
        assertNull(Params.date(brut));
    }

    @Test
    void texteSansEspacesAutour() {
        assertEquals("Éloïse Martin", Params.texte("  Éloïse Martin  "));
    }

    @Test
    void entierValide() {
        assertEquals(12L, Params.entier(" 12 "));
    }

    @ParameterizedTest
    @ValueSource(strings = {"douze", "12.5", "12a", "99999999999999999999"})
    void entierInvalide(String brut) {
        assertNull(Params.entier(brut));
    }

    @Test
    void montantAvecPoint() {
        assertEquals(new BigDecimal("12.50"), Params.montant("12.50"));
    }

    @Test
    void montantAvecVirgule() {
        assertEquals(new BigDecimal("12.50"), Params.montant("12,5"));
    }

    @Test
    void montantEntierADeuxDecimales() {
        assertEquals(new BigDecimal("300.00"), Params.montant("300"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"12.345", "12,50 €", "1e5", "douze", "12.", ",5", "1 200,00"})
    void montantInvalide(String brut) {
        assertNull(Params.montant(brut));
    }

    @Test
    void dateAuFormatDuChampDate() {
        assertEquals(LocalDate.of(2026, 11, 2), Params.date("2026-11-02"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"02/11/2026", "2026-02-30", "2026-13-01", "demain"})
    void dateInvalide(String brut) {
        assertNull(Params.date(brut));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   ", "abc", "-1", "-100", "2.5", "1e3", "99999999999999999999"})
    void pageAbsenteNegativeOuInvalideDonneLaPremierePage(String brut) {
        assertEquals(0, Params.page(brut));
    }

    @Test
    void pageValideCommenceA0() {
        assertEquals(0, Params.page("0"));
        assertEquals(3, Params.page("3"));
        assertEquals(4, Params.page(" 4 "));
    }

    @ParameterizedTest
    @ValueSource(strings = {"1000001", "2147483647", "2147483648", "9999999999"})
    void pageTropGrandeEstPlafonnee(String brut) {
        assertEquals(Params.PAGE_MAX, Params.page(brut));
    }

    @Test
    void laPageMaximaleDonneUnDecalageQuiTientDansUnEntier() {
        // page * taille est calculé en entiers par le DAO générique : il ne doit jamais déborder.
        long decalage = (long) Params.PAGE_MAX * Page.TAILLE;

        assertEquals(Params.PAGE_MAX, Params.page(String.valueOf(Params.PAGE_MAX)));
        assertTrue(decalage <= Integer.MAX_VALUE);
    }
}
