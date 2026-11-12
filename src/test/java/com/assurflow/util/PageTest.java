package com.assurflow.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PageTest {

    private static Page<String> page(int numero, long total) {
        return new Page<>(List.of(), numero, Page.TAILLE, total);
    }

    @Test
    void laTailleParDefautEstVingt() {
        assertEquals(20, Page.TAILLE);
    }

    @ParameterizedTest(name = "{0} élément(s) -> {1} page(s)")
    @CsvSource({"0, 1", "1, 1", "19, 1", "20, 1", "21, 2", "40, 2", "41, 3", "100, 5"})
    void nombreDePages(long total, int attendu) {
        assertEquals(attendu, page(0, total).getNombrePages());
    }

    @Test
    void uneListeVideALUnePageVideEtNonZero() {
        Page<String> vide = new Page<>(List.of(), 0, Page.TAILLE, 0);

        assertEquals(1, vide.getNombrePages());
        assertTrue(vide.isPremiere());
        assertTrue(vide.isDerniere());
    }

    @Test
    void premiereEtDerniere() {
        // 45 éléments : 3 pages (20 + 20 + 5)
        assertTrue(page(0, 45).isPremiere());
        assertFalse(page(0, 45).isDerniere());
        assertFalse(page(1, 45).isPremiere());
        assertFalse(page(1, 45).isDerniere());
        assertFalse(page(2, 45).isPremiere());
        assertTrue(page(2, 45).isDerniere());
    }

    @Test
    void uneSeulePageEstALaFoisPremiereEtDerniere() {
        assertTrue(page(0, 20).isPremiere());
        assertTrue(page(0, 20).isDerniere());
    }

    @Test
    void numerosPourLesLiensEtLAffichage() {
        // 45 éléments, page du milieu (numéro 1)
        Page<String> milieu = page(1, 45);
        assertEquals(2, milieu.getNumeroAffiche());
        assertEquals(0, milieu.getNumeroPrecedent());
        assertEquals(2, milieu.getNumeroSuivant());
    }

    @Test
    void lesLiensNeSortentPasDesBornes() {
        assertEquals(0, page(0, 45).getNumeroPrecedent());
        assertEquals(1, page(0, 45).getNumeroSuivant());
        assertEquals(1, page(2, 45).getNumeroPrecedent());
        assertEquals(2, page(2, 45).getNumeroSuivant());
        assertEquals(0, page(0, 0).getNumeroSuivant());
    }

    @Test
    void unePageAuDelaDeLaDerniereRamenePrecedentSurUnePageQuiExiste() {
        // ?page=99 pour 3 pages : « Précédent » mène à la page numéro 2, la dernière.
        Page<String> horsLimites = page(99, 45);

        assertTrue(horsLimites.isDerniere());
        assertEquals(2, horsLimites.getNumeroPrecedent());
        assertEquals(2, horsLimites.getNumeroSuivant());
    }

    @Test
    void lesGettersPourLesJsp() {
        Page<String> p = new Page<>(List.of("a", "b"), 1, 20, 22);

        assertEquals(List.of("a", "b"), p.getElements());
        assertEquals(1, p.getNumero());
        assertEquals(20, p.getTaille());
        assertEquals(22L, p.getTotal());
        assertEquals(2, p.getNombrePages());
    }

    @Test
    void laListeDElementsNEstPasModifiableApresCoup() {
        List<String> source = new ArrayList<>(List.of("a"));
        Page<String> p = new Page<>(source, 0, 20, 1);
        source.add("b");

        assertEquals(List.of("a"), p.getElements());
        assertThrows(UnsupportedOperationException.class, () -> p.getElements().add("c"));
    }

    @Test
    void desValeursImpossiblesSontRefusees() {
        assertThrows(IllegalArgumentException.class, () -> new Page<>(List.of(), -1, 20, 0));
        assertThrows(IllegalArgumentException.class, () -> new Page<>(List.of(), 0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new Page<>(List.of(), 0, 20, -1));
    }
}
