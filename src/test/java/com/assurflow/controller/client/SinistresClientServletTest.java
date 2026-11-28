package com.assurflow.controller.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.assurflow.model.Client;
import com.assurflow.model.Contrat;
import com.assurflow.model.Sinistre;
import com.assurflow.model.StatutSinistre;
import com.assurflow.model.TypeSinistre;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class SinistresClientServletTest {

    @Test
    void unTypeConnuEstLu() {
        assertEquals(TypeSinistre.VOL, SinistresClientServlet.type("VOL"));
        assertEquals(TypeSinistre.DEGAT_DES_EAUX, SinistresClientServlet.type(" DEGAT_DES_EAUX "));
    }

    @Test
    void unTypeAbsentOuInconnuDonneNull() {
        assertNull(SinistresClientServlet.type(null));
        assertNull(SinistresClientServlet.type(""));
        assertNull(SinistresClientServlet.type("vol"));
        assertNull(SinistresClientServlet.type("TEMPETE"));
    }

    @Test
    void lesValeursSaisiesSontNettoyeesEtChaqueChampEstPresent() {
        HttpServletRequest req = mock(HttpServletRequest.class);
        when(req.getParameter("contrat")).thenReturn(" 12 ");
        when(req.getParameter("type")).thenReturn("VOL");

        Map<String, String> valeurs = SinistresClientServlet.valeursSaisies(req);

        assertEquals(List.copyOf(SinistresClientServlet.CHAMPS), List.copyOf(valeurs.keySet()));
        assertEquals("12", valeurs.get("contrat"));
        assertEquals("VOL", valeurs.get("type"));
        assertEquals("", valeurs.get("description"));
    }

    private static Sinistre sinistreDuClient(long clientId) {
        Client client = new Client();
        client.setId(clientId);
        Contrat contrat = new Contrat();
        contrat.setClient(client);
        Sinistre sinistre = new Sinistre();
        sinistre.setContrat(contrat);
        return sinistre;
    }

    @Test
    void leSinistreDuClientEstAffiche() {
        Sinistre sinistre = sinistreDuClient(42L);

        assertSame(sinistre, SinistresClientServlet.duClient(Optional.of(sinistre), 42L).orElseThrow());
    }

    @Test
    void leSinistreDUnAutreClientEstTraiteCommeInexistant() {
        Sinistre sinistre = sinistreDuClient(42L);

        assertTrue(SinistresClientServlet.duClient(Optional.of(sinistre), 7L).isEmpty());
        assertTrue(SinistresClientServlet.duClient(Optional.of(sinistre), null).isEmpty());
        assertTrue(SinistresClientServlet.duClient(Optional.empty(), 42L).isEmpty());
    }

    @ParameterizedTest
    @EnumSource(value = StatutSinistre.class, names = {"DECLARE", "EN_ANALYSE"})
    void onPeutAjouterDesPiecesTantQueLeDossierNEstPasDecide(StatutSinistre statut) {
        assertTrue(SinistresClientServlet.peutAjouterPieces(statut, 0));
        assertTrue(SinistresClientServlet.peutAjouterPieces(statut, 4));
        assertFalse(SinistresClientServlet.peutAjouterPieces(statut, 5));
    }

    @ParameterizedTest
    @EnumSource(value = StatutSinistre.class, names = {"ACCEPTE", "REFUSE", "INDEMNISE"})
    void plusDAjoutDePiecesUneFoisLeDossierDecide(StatutSinistre statut) {
        assertFalse(SinistresClientServlet.peutAjouterPieces(statut, 0));
    }
}
