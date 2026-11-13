package com.assurflow.service;

import com.assurflow.dao.ClientDao;
import com.assurflow.dao.ContratDao;
import com.assurflow.dao.GarantieDao;
import com.assurflow.dao.TypeAssuranceDao;
import com.assurflow.dao.UtilisateurDao;
import com.assurflow.model.Client;
import com.assurflow.model.Contrat;
import com.assurflow.model.Garantie;
import com.assurflow.model.StatutContrat;
import com.assurflow.model.TypeAssurance;
import com.assurflow.model.Utilisateur;
import com.assurflow.service.dto.ContratDemande;
import com.assurflow.util.Tx;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Contrats : calcul de la prime, création d'un contrat {@code EN_ATTENTE} et
 * consultation par le client.
 * Les règles valent pour la demande du client comme pour la création par un
 * agent ; elles ne sont écrites qu'ici (document de conception, section 7.2).
 */
public class ContratService {

    static final String CLIENT_INTROUVABLE = "Client introuvable.";
    static final String AGENT_INTROUVABLE = "Agent introuvable.";
    static final String TYPE_INDISPONIBLE = "Ce type d'assurance n'est pas disponible.";
    static final String AUCUNE_GARANTIE = "Choisissez au moins une garantie.";
    static final String GARANTIE_INDISPONIBLE = "Une garantie choisie n'est pas disponible pour ce type d'assurance.";
    static final String FREQUENCE_OBLIGATOIRE = "Choisissez une fréquence de paiement.";
    static final String DATE_DEBUT_OBLIGATOIRE = "La date de début est obligatoire.";
    static final String DATE_FIN_AVANT_DEBUT = "La date de fin doit être après la date de début.";
    static final String DATE_DEBUT_PASSEE = "La date de début ne peut pas être dans le passé.";

    /** Un contrat actif devient renouvelable à moins de 60 jours de sa fin (conception, 7.2). */
    public static final int DELAI_RENOUVELLEMENT_JOURS = 60;

    private final ContratDao contratDao;
    private final ClientDao clientDao;
    private final TypeAssuranceDao typeAssuranceDao;
    private final GarantieDao garantieDao;
    private final UtilisateurDao utilisateurDao;

    public ContratService() {
        this(new ContratDao(), new ClientDao(), new TypeAssuranceDao(), new GarantieDao(), new UtilisateurDao());
    }

    ContratService(ContratDao contratDao, ClientDao clientDao, TypeAssuranceDao typeAssuranceDao,
                   GarantieDao garantieDao, UtilisateurDao utilisateurDao) {
        this.contratDao = contratDao;
        this.clientDao = clientDao;
        this.typeAssuranceDao = typeAssuranceDao;
        this.garantieDao = garantieDao;
        this.utilisateurDao = utilisateurDao;
    }

    /**
     * Prime annuelle : prix de base du type + somme des tarifs annuels des
     * garanties, arrondie à 2 décimales.
     */
    public BigDecimal calculerPrime(TypeAssurance type, Set<Garantie> garanties) {
        BigDecimal prime = type.getPrixBase();
        for (Garantie garantie : garanties) {
            prime = prime.add(garantie.getTarifAnnuel());
        }
        return prime.setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Crée un contrat {@code EN_ATTENTE}, avec un nouveau numéro {@code CTR-…} et
     * sa prime figée aux tarifs du jour. Sans date de fin, le contrat dure un an
     * ({@code dateDebut + 1 an - 1 jour}).
     *
     * @param agentId agent qui crée le contrat, ou {@code null} pour une demande du client
     * @throws RegleMetierException si une règle de la section 7.2 n'est pas respectée ;
     *                              rien n'est alors enregistré
     */
    public Contrat creer(ContratDemande d, Long agentId) {
        return Tx.call(em -> {
            Client client = clientDao.findById(d.clientId())
                    .orElseThrow(() -> new RegleMetierException(CLIENT_INTROUVABLE));
            Utilisateur agent = agentId == null ? null : utilisateurDao.findById(agentId)
                    .orElseThrow(() -> new RegleMetierException(AGENT_INTROUVABLE));
            TypeAssurance type = typeDisponible(d.typeAssuranceId());
            Set<Garantie> garanties = garantiesChoisies(d.garantieIds(), type);
            if (d.frequencePaiement() == null) {
                throw new RegleMetierException(FREQUENCE_OBLIGATOIRE);
            }
            LocalDate dateFin = verifierDates(d.dateDebut(), d.dateFin(), agentId == null);

            Contrat contrat = new Contrat();
            contrat.setNumero(contratDao.nextNumero());
            contrat.setClient(client);
            contrat.setTypeAssurance(type);
            contrat.setGaranties(garanties);
            contrat.setAgent(agent);
            contrat.setDateDebut(d.dateDebut());
            contrat.setDateFin(dateFin);
            contrat.setPrime(calculerPrime(type, garanties));
            contrat.setFrequencePaiement(d.frequencePaiement());
            contrat.setStatut(StatutContrat.EN_ATTENTE);
            return contratDao.save(contrat);
        });
    }

    /**
     * Prime annuelle qu'aurait le contrat, affichée avant que le client confirme sa
     * demande. Mêmes règles que {@link #creer} pour le type et les garanties ;
     * rien n'est enregistré.
     *
     * @throws RegleMetierException si le type n'est pas disponible ou si une garantie est refusée
     */
    public BigDecimal estimerPrime(Long typeAssuranceId, Set<Long> garantieIds) {
        TypeAssurance type = typeDisponible(typeAssuranceId);
        return calculerPrime(type, garantiesChoisies(garantieIds, type));
    }

    /** Contrats du client {@code clientId}, du plus récent au plus ancien. */
    public List<Contrat> contratsDuClient(Long clientId) {
        return contratDao.findByClient(clientId);
    }

    /**
     * Contrat {@code contratId}, avec son type et ses garanties, seulement s'il
     * appartient au client {@code clientId}. Vide sinon : le contrat d'un autre
     * client est traité comme inexistant (404, document de conception 5.3).
     */
    public Optional<Contrat> contratDuClient(Long contratId, Long clientId) {
        if (clientId == null) {
            return Optional.empty();
        }
        return contratDao.findDetail(contratId)
                .filter(c -> clientId.equals(c.getClient().getId()));
    }

    /**
     * Indique si le contrat peut être renouvelé : {@code ACTIF} et à moins de
     * {@value #DELAI_RENOUVELLEMENT_JOURS} jours de sa date de fin.
     */
    public boolean estRenouvelable(Contrat contrat, LocalDate aujourdhui) {
        return contrat.getStatut() == StatutContrat.ACTIF
                && !contrat.getDateFin().isAfter(aujourdhui.plusDays(DELAI_RENOUVELLEMENT_JOURS));
    }

    /** Type actif, avec ses garanties disponibles chargées. */
    private TypeAssurance typeDisponible(Long id) {
        return typeAssuranceDao.findAvecGaranties(id)
                .filter(TypeAssurance::isActif)
                .orElseThrow(() -> new RegleMetierException(TYPE_INDISPONIBLE));
    }

    /** Au moins une garantie ; chacune existe, est active et fait partie des garanties du type. */
    private Set<Garantie> garantiesChoisies(Set<Long> ids, TypeAssurance type) {
        if (ids == null || ids.isEmpty()) {
            throw new RegleMetierException(AUCUNE_GARANTIE);
        }
        Set<Garantie> garanties = new HashSet<>();
        for (Long id : ids) {
            Garantie garantie = garantieDao.findById(id)
                    .filter(Garantie::isActif)
                    .filter(g -> type.getGarantiesDisponibles().contains(g))
                    .orElseThrow(() -> new RegleMetierException(GARANTIE_INDISPONIBLE));
            garanties.add(garantie);
        }
        return garanties;
    }

    /**
     * Vérifie les dates et renvoie la date de fin retenue.
     *
     * @param demandeClient vrai pour une demande du client : la date de début ne peut pas être passée
     */
    private static LocalDate verifierDates(LocalDate dateDebut, LocalDate dateFin, boolean demandeClient) {
        if (dateDebut == null) {
            throw new RegleMetierException(DATE_DEBUT_OBLIGATOIRE);
        }
        if (demandeClient && dateDebut.isBefore(LocalDate.now())) {
            throw new RegleMetierException(DATE_DEBUT_PASSEE);
        }
        LocalDate fin = dateFin != null ? dateFin : dateDebut.plusYears(1).minusDays(1);
        if (!fin.isAfter(dateDebut)) {
            throw new RegleMetierException(DATE_FIN_AVANT_DEBUT);
        }
        return fin;
    }
}
