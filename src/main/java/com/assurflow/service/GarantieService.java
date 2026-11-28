package com.assurflow.service;

import com.assurflow.dao.GarantieDao;
import com.assurflow.model.Garantie;
import com.assurflow.service.dto.GarantieDemande;
import com.assurflow.util.Tx;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Catalogue des garanties géré par l'agent : création, modification, suppression
 * et réactivation. Une garantie utilisée par un contrat est désactivée et non
 * supprimée, pour rester affichée sur les contrats existants (conception, 7.3).
 */
public class GarantieService {

    public static final String CODE_EXISTANT = "Ce code existe déjà.";
    static final String GARANTIE_INTROUVABLE = "Cette garantie n'existe pas.";

    /** Ce qu'a fait {@link #supprimerOuDesactiver}. */
    public enum Action {
        SUPPRIMEE,
        DESACTIVEE
    }

    private final GarantieDao garantieDao;

    public GarantieService() {
        this(new GarantieDao());
    }

    GarantieService(GarantieDao garantieDao) {
        this.garantieDao = garantieDao;
    }

    /** Toutes les garanties, actives ou non, triées par nom. */
    public List<Garantie> lister() {
        return garantieDao.findAll().stream()
                .sorted(Comparator.comparing(Garantie::getNom, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    /** Garantie d'identifiant {@code id}, active ou non. */
    public Optional<Garantie> trouver(Long id) {
        return id == null ? Optional.empty() : garantieDao.findById(id);
    }

    /**
     * Crée une garantie active.
     *
     * @throws RegleMetierException si le code existe déjà
     */
    public Garantie creer(GarantieDemande d) {
        return Tx.call(em -> {
            if (garantieDao.findByCode(d.code()).isPresent()) {
                throw new RegleMetierException(CODE_EXISTANT);
            }
            Garantie garantie = new Garantie();
            garantie.setCode(d.code());
            remplir(garantie, d);
            return garantieDao.save(garantie);
        });
    }

    /**
     * Modifie le nom, la description, le plafond, la franchise et le tarif. Le code
     * ne change jamais : celui de la demande est ignoré. Le tarif ne touche pas
     * les primes des contrats existants, figées à la souscription.
     *
     * @throws RegleMetierException si la garantie n'existe pas
     */
    public Garantie modifier(Long id, GarantieDemande d) {
        return Tx.call(em -> {
            Garantie garantie = garantieDao.findById(id)
                    .orElseThrow(() -> new RegleMetierException(GARANTIE_INTROUVABLE));
            remplir(garantie, d);
            return garantieDao.save(garantie);
        });
    }

    /**
     * Supprime la garantie si aucun contrat ne la comporte ; sinon la désactive
     * ({@code actif = false}), ce qui la retire de la souscription sans toucher aux contrats.
     *
     * @return l'action réellement faite
     * @throws RegleMetierException si la garantie n'existe pas
     */
    public Action supprimerOuDesactiver(Long id) {
        return Tx.call(em -> {
            Garantie garantie = garantieDao.findById(id)
                    .orElseThrow(() -> new RegleMetierException(GARANTIE_INTROUVABLE));
            if (garantieDao.isUtilisee(id)) {
                garantie.setActif(false);
                garantieDao.save(garantie);
                return Action.DESACTIVEE;
            }
            garantieDao.retirerDesTypes(id);
            garantieDao.delete(garantie);
            return Action.SUPPRIMEE;
        });
    }

    /**
     * Rend une garantie désactivée à nouveau proposée à la souscription.
     *
     * @throws RegleMetierException si la garantie n'existe pas
     */
    public Garantie reactiver(Long id) {
        return Tx.call(em -> {
            Garantie garantie = garantieDao.findById(id)
                    .orElseThrow(() -> new RegleMetierException(GARANTIE_INTROUVABLE));
            garantie.setActif(true);
            return garantieDao.save(garantie);
        });
    }

    private static void remplir(Garantie garantie, GarantieDemande d) {
        garantie.setNom(d.nom().trim());
        garantie.setDescription(d.description() == null ? "" : d.description().trim());
        garantie.setPlafond(d.plafond());
        garantie.setFranchise(d.franchise());
        garantie.setTarifAnnuel(d.tarifAnnuel());
    }
}
