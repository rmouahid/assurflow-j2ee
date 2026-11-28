package com.assurflow.service;

import com.assurflow.dao.ContratDao;
import com.assurflow.dao.SinistreDao;
import com.assurflow.service.dto.DemandeLigne;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** Historique commun des souscriptions et des sinistres d'un client. */
public class HistoriqueService {

    private final ContratDao contratDao;
    private final SinistreDao sinistreDao;

    public HistoriqueService() {
        this(new ContratDao(), new SinistreDao());
    }

    HistoriqueService(ContratDao contratDao, SinistreDao sinistreDao) {
        this.contratDao = contratDao;
        this.sinistreDao = sinistreDao;
    }

    /** Liste les demandes du client de la plus récente à la plus ancienne. */
    public List<DemandeLigne> demandesDuClient(Long clientId) {
        if (clientId == null) {
            return List.of();
        }
        Stream<DemandeLigne> souscriptions = contratDao.findByClient(clientId).stream()
                .map(c -> new DemandeLigne(DemandeLigne.SOUSCRIPTION, c.getNumero(), c.getDateCreation(),
                        c.getStatut().name(), "/client/contrats/" + c.getId()));
        Stream<DemandeLigne> sinistres = sinistreDao.findByClient(clientId).stream()
                .map(s -> new DemandeLigne(DemandeLigne.SINISTRE, s.getNumero(), s.getDateDeclaration(),
                        s.getStatut().name(), "/client/sinistres/" + s.getId()));
        return Stream.concat(souscriptions, sinistres)
                .sorted(Comparator.comparing(DemandeLigne::date).reversed())
                .toList();
    }
}
