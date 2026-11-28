package com.assurflow.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.assurflow.dao.ContratDao;
import com.assurflow.dao.SinistreDao;
import com.assurflow.model.Contrat;
import com.assurflow.model.Sinistre;
import com.assurflow.model.StatutContrat;
import com.assurflow.model.StatutSinistre;
import com.assurflow.service.dto.DemandeLigne;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class HistoriqueServiceTest {

    @Test
    void fusionneLesDeuxHistoriquesParDateDecroissanteAvecLesLiensDeDetail() {
        ContratDao contratDao = mock(ContratDao.class);
        SinistreDao sinistreDao = mock(SinistreDao.class);
        HistoriqueService service = new HistoriqueService(contratDao, sinistreDao);
        LocalDateTime matin = LocalDateTime.of(2026, 11, 20, 9, 0);
        LocalDateTime midi = matin.plusHours(3);
        LocalDateTime soir = matin.plusHours(8);
        Contrat ancien = contrat(7L, "CTR-2026-000007", matin, StatutContrat.ACTIF);
        Contrat recent = contrat(8L, "CTR-2026-000008", soir, StatutContrat.EN_ATTENTE);
        Sinistre sinistre = new Sinistre();
        sinistre.setId(2L);
        sinistre.setNumero("SIN-2026-000002");
        sinistre.setDateDeclaration(midi);
        sinistre.setStatut(StatutSinistre.EN_ANALYSE);
        when(contratDao.findByClient(5L)).thenReturn(List.of(recent, ancien));
        when(sinistreDao.findByClient(5L)).thenReturn(List.of(sinistre));

        assertEquals(List.of(
                new DemandeLigne("Souscription", "CTR-2026-000008", soir, "EN_ATTENTE", "/client/contrats/8"),
                new DemandeLigne("Sinistre", "SIN-2026-000002", midi, "EN_ANALYSE", "/client/sinistres/2"),
                new DemandeLigne("Souscription", "CTR-2026-000007", matin, "ACTIF", "/client/contrats/7")
        ), service.demandesDuClient(5L));
    }

    private static Contrat contrat(Long id, String numero, LocalDateTime date, StatutContrat statut) {
        Contrat contrat = new Contrat();
        contrat.setId(id);
        contrat.setNumero(numero);
        contrat.setDateCreation(date);
        contrat.setStatut(statut);
        return contrat;
    }
}
