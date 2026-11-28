package com.assurflow.service;

import com.assurflow.dao.GarantieDao;
import com.assurflow.dao.TypeAssuranceDao;
import com.assurflow.model.Garantie;
import com.assurflow.model.TypeAssurance;
import com.assurflow.service.dto.TypeAssuranceDemande;
import com.assurflow.service.dto.TypeAssuranceLigne;
import com.assurflow.util.Tx;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Catalogue des types d'assurance géré par l'administrateur : création, modification,
 * désactivation et réactivation. Un type n'est jamais supprimé : désactivé, il n'est
 * plus proposé à la souscription mais ses contrats restent consultables (conception, 7.3).
 */
public class TypeAssuranceService {

    public static final String CODE_EXISTANT = "Ce code existe déjà.";
    static final String TYPE_INTROUVABLE = "Ce type d'assurance n'existe pas.";
    static final String GARANTIE_INVALIDE = "Choisissez uniquement des garanties actives.";

    private final TypeAssuranceDao typeDao;
    private final GarantieDao garantieDao;

    public TypeAssuranceService() {
        this(new TypeAssuranceDao(), new GarantieDao());
    }

    TypeAssuranceService(TypeAssuranceDao typeDao, GarantieDao garantieDao) {
        this.typeDao = typeDao;
        this.garantieDao = garantieDao;
    }

    /** Tous les types, actifs ou non, triés par nom, avec leur nombre de contrats. */
    public List<TypeAssuranceLigne> lister() {
        Map<Long, Long> contrats = typeDao.compterContrats();
        return typeDao.findAllAvecGaranties().stream()
                .map(t -> new TypeAssuranceLigne(t, contrats.getOrDefault(t.getId(), 0L)))
                .toList();
    }

    /** Type d'identifiant {@code id}, actif ou non, avec ses garanties chargées. */
    public Optional<TypeAssurance> trouver(Long id) {
        return typeDao.findAvecGaranties(id);
    }

    /** Garanties que l'administrateur peut associer à un type : les garanties actives. */
    public List<Garantie> garantiesProposees() {
        return garantieDao.findActives();
    }

    /**
     * Crée un type actif, disponible aussitôt à la souscription.
     *
     * @throws RegleMetierException si le code existe déjà ou si une garantie est inconnue ou désactivée
     */
    public TypeAssurance creer(TypeAssuranceDemande d) {
        return Tx.call(em -> {
            if (typeDao.findByCode(d.code()).isPresent()) {
                throw new RegleMetierException(CODE_EXISTANT);
            }
            TypeAssurance type = new TypeAssurance();
            type.setCode(d.code());
            remplir(type, d);
            return typeDao.save(type);
        });
    }

    /**
     * Modifie le nom, la description, le prix de base et les garanties disponibles. Le code
     * ne change jamais : celui de la demande est ignoré. Les contrats existants gardent leurs
     * propres garanties : retirer une garantie du type ne les touche pas.
     *
     * @throws RegleMetierException si le type n'existe pas, ou si une garantie est inconnue ou désactivée
     */
    public TypeAssurance modifier(Long id, TypeAssuranceDemande d) {
        return Tx.call(em -> {
            TypeAssurance type = typeDao.findById(id)
                    .orElseThrow(() -> new RegleMetierException(TYPE_INTROUVABLE));
            remplir(type, d);
            return typeDao.save(type);
        });
    }

    /**
     * Retire le type de la souscription ; ses contrats restent consultables.
     *
     * @throws RegleMetierException si le type n'existe pas
     */
    public TypeAssurance desactiver(Long id) {
        return changerEtat(id, false);
    }

    /**
     * Propose de nouveau le type à la souscription.
     *
     * @throws RegleMetierException si le type n'existe pas
     */
    public TypeAssurance reactiver(Long id) {
        return changerEtat(id, true);
    }

    private TypeAssurance changerEtat(Long id, boolean actif) {
        return Tx.call(em -> {
            TypeAssurance type = typeDao.findById(id)
                    .orElseThrow(() -> new RegleMetierException(TYPE_INTROUVABLE));
            type.setActif(actif);
            return typeDao.save(type);
        });
    }

    private void remplir(TypeAssurance type, TypeAssuranceDemande d) {
        Set<Garantie> garanties = new HashSet<>();
        for (Long garantieId : d.garantieIds()) {
            Garantie garantie = garantieDao.findById(garantieId)
                    .filter(Garantie::isActif)
                    .orElseThrow(() -> new RegleMetierException(GARANTIE_INVALIDE));
            garanties.add(garantie);
        }
        type.setNom(d.nom().trim());
        type.setDescription(d.description() == null ? "" : d.description().trim());
        type.setPrixBase(d.prixBase());
        type.setGarantiesDisponibles(garanties);
    }
}
