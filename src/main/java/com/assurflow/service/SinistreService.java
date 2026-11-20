package com.assurflow.service;

import com.assurflow.dao.ContratDao;
import com.assurflow.dao.HistoriqueStatutSinistreDao;
import com.assurflow.dao.SinistreDao;
import com.assurflow.model.Contrat;
import com.assurflow.model.Garantie;
import com.assurflow.model.HistoriqueStatutSinistre;
import com.assurflow.model.Sinistre;
import com.assurflow.model.StatutContrat;
import com.assurflow.model.StatutSinistre;
import com.assurflow.service.dto.SinistreDemande;
import com.assurflow.util.Tx;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Sinistres : déclaration par le client (document de conception, 7.4). Les règles
 * sont écrites ici, jamais dans une servlet.
 */
public class SinistreService {

    static final String CONTRAT_INTROUVABLE = "Contrat introuvable.";
    static final String CONTRAT_NON_ACTIF = "Un sinistre ne peut être déclaré que sur un contrat actif.";
    static final String GARANTIE_HORS_CONTRAT = "Cette garantie ne fait pas partie du contrat.";
    static final String DATE_HORS_PERIODE =
            "La date doit être comprise dans la période du contrat et ne pas être future.";

    private final SinistreDao sinistreDao;
    private final ContratDao contratDao;
    private final HistoriqueStatutSinistreDao historiqueDao;

    public SinistreService() {
        this(new SinistreDao(), new ContratDao(), new HistoriqueStatutSinistreDao());
    }

    SinistreService(SinistreDao sinistreDao, ContratDao contratDao, HistoriqueStatutSinistreDao historiqueDao) {
        this.sinistreDao = sinistreDao;
        this.contratDao = contratDao;
        this.historiqueDao = historiqueDao;
    }

    /**
     * Contrats du client {@code clientId} sur lesquels il peut déclarer un sinistre : ses
     * contrats {@code ACTIF}, du plus récent au plus ancien. Vide pour un {@code clientId} nul.
     */
    public List<Contrat> contratsDeclarables(Long clientId) {
        if (clientId == null) {
            return List.of();
        }
        return contratDao.findByClient(clientId).stream()
                .filter(c -> c.getStatut() == StatutContrat.ACTIF)
                .toList();
    }

    /**
     * Déclare un sinistre pour le client {@code clientId} : statut {@code DECLARE}, nouveau
     * numéro {@code SIN-…} et première ligne d'historique (aucun statut → {@code DECLARE}).
     * La demande doit avoir été validée par {@code SinistreValidator}.
     *
     * @param clientId client connecté, pris dans la session et jamais dans la requête
     * @throws RegleMetierException si le contrat n'est pas un contrat du client (même message que
     *         s'il n'existait pas), s'il n'est pas actif, si la garantie n'en fait pas partie ou si
     *         la date de survenance sort de la période du contrat ; rien n'est alors enregistré
     */
    public Sinistre declarer(Long clientId, SinistreDemande d) {
        return declarer(clientId, d, LocalDate.now());
    }

    Sinistre declarer(Long clientId, SinistreDemande d, LocalDate aujourdhui) {
        return Tx.call(em -> {
            // le contrat d'un autre client est traité exactement comme un contrat inexistant
            Contrat contrat = contratDao.findDetail(d.contratId())
                    .filter(c -> clientId != null && clientId.equals(c.getClient().getId()))
                    .orElseThrow(() -> new RegleMetierException(CONTRAT_INTROUVABLE));
            if (contrat.getStatut() != StatutContrat.ACTIF) {
                throw new RegleMetierException(CONTRAT_NON_ACTIF);
            }
            Garantie garantie = contrat.getGaranties().stream()
                    .filter(g -> g.getId().equals(d.garantieId()))
                    .findFirst()
                    .orElseThrow(() -> new RegleMetierException(GARANTIE_HORS_CONTRAT));
            LocalDate date = d.dateSurvenance();
            if (date == null || date.isAfter(aujourdhui)
                    || date.isBefore(contrat.getDateDebut()) || date.isAfter(contrat.getDateFin())) {
                throw new RegleMetierException(DATE_HORS_PERIODE);
            }

            Sinistre sinistre = new Sinistre();
            sinistre.setNumero(sinistreDao.nextNumero());
            sinistre.setContrat(contrat);
            sinistre.setGarantie(garantie);
            sinistre.setTypeSinistre(d.typeSinistre());
            sinistre.setDateSurvenance(date);
            sinistre.setDateDeclaration(LocalDateTime.now());
            sinistre.setMontantEstime(d.montantEstime());
            sinistre.setDescription(d.description().trim());
            sinistre.setStatut(StatutSinistre.DECLARE);
            sinistreDao.save(sinistre);

            // première ligne de l'historique, faite par le client lui-même
            HistoriqueStatutSinistre ligne = new HistoriqueStatutSinistre();
            ligne.setSinistre(sinistre);
            ligne.setAncienStatut(null);
            ligne.setNouveauStatut(StatutSinistre.DECLARE);
            ligne.setAuteur(contrat.getClient().getUtilisateur());
            ligne.setDateChangement(sinistre.getDateDeclaration());
            historiqueDao.save(ligne);
            return sinistre;
        });
    }
}
