package com.assurflow.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class TypeSinistreTest {

    @Test
    void degatDesEauxADesAccents() {
        assertEquals("Dégât des eaux", TypeSinistre.DEGAT_DES_EAUX.libelle());
    }

    @Test
    void libelleLisibleAussiParLeGetterPourLesJsp() {
        assertEquals("Vol", TypeSinistre.VOL.getLibelle());
    }

    @ParameterizedTest
    @EnumSource(TypeSinistre.class)
    void chaqueTypeALeLibelleDifferentDeSonNomTechnique(TypeSinistre type) {
        assertFalse(type.libelle().isBlank());
        assertFalse(type.libelle().contains("_"));
    }
}
