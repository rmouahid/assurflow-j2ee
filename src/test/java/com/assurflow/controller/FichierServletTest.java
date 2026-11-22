package com.assurflow.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class FichierServletTest {

    @Test
    void leNomEstEchappeDansLEnTete() {
        assertEquals("inline; filename=\"a__b_.pdf\"; filename*=UTF-8''a%22%5Cb%0A.pdf",
                FichierServlet.dispositionInline("a\"\\b\n.pdf"));
    }

    @Test
    void lesAccentsPassentParLaVersionUtf8() {
        assertEquals("inline; filename=\"d_claration.pdf\"; filename*=UTF-8''d%C3%A9claration.pdf",
                FichierServlet.dispositionInline("déclaration.pdf"));
    }
}
