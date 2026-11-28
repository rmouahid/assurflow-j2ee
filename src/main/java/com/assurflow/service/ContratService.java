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
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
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

    static final String CONTRAT_INTROUVABLE = "Contrat introuvable.";
    static final String NON_MODIFIABLE = "Ce contrat ne peut plus être modifié.";
    static final String STATUT_NON_RENOUVELABLE = "Seul un contrat actif ou expiré peut être renouvelé.";
    static final String RENOUVELLEMENT_TROP_TOT =
            "Un contrat actif ne peut être renouvelé qu'à moins de 60 jours de sa fin.";
    static final String DEJA_RENOUVELE = "Ce contrat a déjà été renouvelé.";
    static final String AUCUNE_GARANTIE_DISPONIBLE = "Aucune garantie de ce contrat n'est encore disponible.";
    static final String SEULES_GARANTIES = "Sur un contrat actif, seules les garanties peuvent être modifiées.";
    static final String MOTIF_OBLIGATOIRE = "Le motif est obligatoire (5 caractères minimum).";
    static final String MOTIF_TROP_LONG = "Le motif ne doit pas dépasser 500 caractères.";
    static final int MOTIF_MIN = 5;
    static final int MOTIF_MAX = 500;

    /**
     * Transitions de statut autorisées (conception 7.2) ; toute autre est refusée.
     * {@code EXPIRE} n'est atteint que par la tâche d'expiration automatique.
     */
    private static final Map<StatutContrat, Set<StatutContrat>> TRANSITIONS = new EnumMap<>(Map.of(
            StatutContrat.EN_ATTENTE, EnumSet.of(StatutContrat.ACTIF, StatutContrat.RESILIE),
            StatutContrat.ACTIF, EnumSet.of(StatutContrat.SUSPENDU, StatutContrat.RESILIE, StatutContrat.EXPIRE),
            StatutContrat.SUSPENDU, EnumSet.of(StatutContrat.ACTIF, StatutContrat.RESILIE, StatutContrat.EXPIRE),
            StatutContrat.EXPIRE, EnumSet.noneOf(StatutContrat.class),
            StatutContrat.RESILIE, EnumSet.noneOf(StatutContrat.class)));

    private final ContratDao contratDao;
    private final ClientDao clientDao;
    private final TypeAssuranceDao typeAssuranceDao;
    private final GarantieDao garantieDao;
    private final UtilisateurDao utilisateurDao;
    private final PaiementService paiementService;

    public ContratService() {
        this(new ContratDao(), new ClientDao(), new TypeAssuranceDao(), new GarantieDao(), new UtilisateurDao(),
                new PaiementService());
    }

    ContratService(ContratDao contratDao, ClientDao clientDao, TypeAssuranceDao typeAssuranceDao,
                   GarantieDao garantieDao, UtilisateurDao utilisateurDao, PaiementService paiementService) {
        this.contratDao = contratDao;
        this.clientDao = clientDao;
        this.typeAssuranceDao = typeAssuranceDao;
        this.garantieDao = garantieDao;
        this.utilisateurDao = utilisateurDao;
        this.paiementService = paiementService;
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

    /**
     * Expire les contrats échus (conception 7.2) : chaque contrat {@code ACTIF} ou
     * {@code SUSPENDU} dont la date de fin est passée devient {@code EXPIRE}, et ses
     * échéances en attente datées après sa fin sont annulées. Tout se fait dans une seule
     * transaction. Appelé au démarrage puis chaque nuit par {@code ExpirationListener}.
     *
     * @return le nombre de contrats expirés
     */
    public int expirerContratsEchus(LocalDate aujourdhui) {
        return Tx.call(em -> {
            int expires = 0;
            for (Contrat c : contratDao.findEchus(aujourdhui)) {
                boolean echu = (c.getStatut() == StatutContrat.ACTIF || c.getStatut() == StatutContrat.SUSPENDU)
                        && c.getDateFin().isBefore(aujourdhui);
                if (!echu) {
                    continue;
                }
                verifierTransition(c.getStatut(), StatutContrat.EXPIRE);
                c.setStatut(StatutContrat.EXPIRE);
                paiementService.annulerEcheancesApres(c, c.getDateFin());
                contratDao.save(c);
                expires++;
            }
            return expires;
        });
    }

    /**
     * Indique si l'agent peut renouveler le contrat (conception 7.2 et 15) : {@code ACTIF}
     * à moins de {@value #DELAI_RENOUVELLEMENT_JOURS} jours de sa fin, ou {@code EXPIRE},
     * et pas déjà renouvelé. Sert au bouton « Renouveler » ; {@link #renouveler} revérifie.
     */
    public boolean peutEtreRenouvele(Contrat contrat, boolean dejaRenouvele, LocalDate aujourdhui) {
        return !dejaRenouvele
                && (contrat.getStatut() == StatutContrat.EXPIRE || estRenouvelable(contrat, aujourdhui));
    }

    /**
     * Renouvelle un contrat : crée un nouveau contrat {@code EN_ATTENTE} lié à l'ancien
     * ({@code contratOrigine}), pour le même client, le même type et la même fréquence, avec
     * les garanties de l'ancien qui sont encore actives et disponibles pour le type, et une
     * prime aux tarifs actuels. Il commence le lendemain de la fin de l'ancien (aujourd'hui
     * si l'ancien est expiré) et dure un an. L'ancien contrat n'est pas modifié.
     *
     * @param agentId agent qui renouvelle ; devient l'agent du nouveau contrat
     * @throws RegleMetierException statut non éligible, plus de 60 jours avant la fin, contrat
     *                              déjà renouvelé, ou plus aucune garantie disponible
     */
    public Contrat renouveler(Long id, Long agentId) {
        return renouveler(id, agentId, LocalDate.now());
    }

    Contrat renouveler(Long id, Long agentId, LocalDate aujourdhui) {
        return Tx.call(em -> {
            Contrat ancien = contratDao.findById(id)
                    .orElseThrow(() -> new RegleMetierException(CONTRAT_INTROUVABLE));
            StatutContrat statut = ancien.getStatut();
            if (statut != StatutContrat.ACTIF && statut != StatutContrat.EXPIRE) {
                throw new RegleMetierException(STATUT_NON_RENOUVELABLE);
            }
            if (statut == StatutContrat.ACTIF && !estRenouvelable(ancien, aujourdhui)) {
                throw new RegleMetierException(RENOUVELLEMENT_TROP_TOT);
            }
            if (contratDao.findRenouvellement(id).isPresent()) {
                throw new RegleMetierException(DEJA_RENOUVELE);
            }
            TypeAssurance type = typeDisponible(ancien.getTypeAssurance().getId());
            Set<Garantie> garanties = new HashSet<>();
            for (Garantie g : ancien.getGaranties()) {
                if (g.isActif() && type.getGarantiesDisponibles().contains(g)) {
                    garanties.add(g);
                }
            }
            if (garanties.isEmpty()) {
                throw new RegleMetierException(AUCUNE_GARANTIE_DISPONIBLE);
            }
            Utilisateur agent = agentId == null ? null : utilisateurDao.findById(agentId)
                    .orElseThrow(() -> new RegleMetierException(AGENT_INTROUVABLE));

            LocalDate debut = statut == StatutContrat.EXPIRE ? aujourdhui : ancien.getDateFin().plusDays(1);
            Contrat nouveau = new Contrat();
            nouveau.setNumero(contratDao.nextNumero());
            nouveau.setClient(ancien.getClient());
            nouveau.setTypeAssurance(type);
            nouveau.setGaranties(garanties);
            nouveau.setAgent(agent);
            nouveau.setDateDebut(debut);
            nouveau.setDateFin(debut.plusYears(1).minusDays(1));
            nouveau.setPrime(calculerPrime(type, garanties));
            nouveau.setFrequencePaiement(ancien.getFrequencePaiement());
            nouveau.setStatut(StatutContrat.EN_ATTENTE);
            nouveau.setContratOrigine(ancien);
            return contratDao.save(nouveau);
        });
    }

    /**
     * Modifie un contrat (conception 7.2) :
     * <ul>
     *     <li>{@code EN_ATTENTE} : type, garanties, dates et fréquence sont modifiables ;
     *         la prime est recalculée ;</li>
     *     <li>{@code ACTIF} : seules les garanties changent (le type, les dates et la
     *         fréquence envoyés doivent être ceux du contrat, ou absents) ; la prime est
     *         recalculée et les échéances en attente régénérées, les échéances payées ne
     *         sont jamais modifiées ;</li>
     *     <li>autre statut : refusé.</li>
     * </ul>
     * Le client du contrat ne change jamais ({@code d.clientId()} est ignoré).
     *
     * @param agentId agent qui modifie (non utilisé pour l'instant : pas d'historique des versions)
     * @throws RegleMetierException si une règle n'est pas respectée ; rien n'est alors modifié
     */
    public Contrat modifier(Long id, ContratDemande d, Long agentId) {
        return Tx.call(em -> {
            Contrat c = contratDao.findById(id)
                    .orElseThrow(() -> new RegleMetierException(CONTRAT_INTROUVABLE));
            if (c.getStatut() == StatutContrat.EN_ATTENTE) {
                modifierEnAttente(c, d);
            } else if (c.getStatut() == StatutContrat.ACTIF) {
                modifierGarantiesActif(c, d);
            } else {
                throw new RegleMetierException(NON_MODIFIABLE);
            }
            return contratDao.save(c);
        });
    }

    /** Contrat en attente : tout est vérifié avant la moindre modification. */
    private void modifierEnAttente(Contrat c, ContratDemande d) {
        TypeAssurance type = typeDisponible(d.typeAssuranceId());
        Set<Garantie> garanties = garantiesChoisies(d.garantieIds(), type);
        if (d.frequencePaiement() == null) {
            throw new RegleMetierException(FREQUENCE_OBLIGATOIRE);
        }
        LocalDate dateFin = verifierDates(d.dateDebut(), d.dateFin(), false);
        c.setTypeAssurance(type);
        c.setGaranties(garanties);
        c.setDateDebut(d.dateDebut());
        c.setDateFin(dateFin);
        c.setFrequencePaiement(d.frequencePaiement());
        c.setPrime(calculerPrime(type, garanties));
    }

    /**
     * Contrat actif : refuse tout changement autre que les garanties, même envoyé par un
     * POST forgé, puis recalcule la prime et régénère les échéances en attente.
     */
    private void modifierGarantiesActif(Contrat c, ContratDemande d) {
        boolean autreChangement =
                (d.typeAssuranceId() != null && !d.typeAssuranceId().equals(c.getTypeAssurance().getId()))
                        || (d.dateDebut() != null && !d.dateDebut().equals(c.getDateDebut()))
                        || (d.dateFin() != null && !d.dateFin().equals(c.getDateFin()))
                        || (d.frequencePaiement() != null && d.frequencePaiement() != c.getFrequencePaiement());
        if (autreChangement) {
            throw new RegleMetierException(SEULES_GARANTIES);
        }
        TypeAssurance type = typeAssuranceDao.findAvecGaranties(c.getTypeAssurance().getId())
                .orElseThrow(() -> new RegleMetierException(TYPE_INDISPONIBLE));
        Set<Garantie> garanties = garantiesChoisies(d.garantieIds(), type);
        c.setGaranties(garanties);
        c.setPrime(calculerPrime(type, garanties));
        paiementService.regenererEcheances(c);
    }

    /**
     * Valide une demande : {@code EN_ATTENTE → ACTIF}. Génère les échéances de
     * paiement ; l'agent qui valide devient l'agent du contrat s'il n'en avait pas.
     */
    public Contrat activer(Long id, Long agentId) {
        return Tx.call(em -> {
            Contrat c = changerStatut(id, EnumSet.of(StatutContrat.EN_ATTENTE), StatutContrat.ACTIF, null, false);
            rattacherAgent(c, agentId);
            paiementService.genererEcheances(c);
            return contratDao.save(c);
        });
    }

    /** Refuse une demande : {@code EN_ATTENTE → RESILIE}, motif obligatoire. */
    public Contrat refuser(Long id, Long agentId, String motif) {
        return Tx.call(em -> {
            Contrat c = changerStatut(id, EnumSet.of(StatutContrat.EN_ATTENTE), StatutContrat.RESILIE, motif, true);
            rattacherAgent(c, agentId);
            return contratDao.save(c);
        });
    }

    /** Suspend un contrat : {@code ACTIF → SUSPENDU}, motif obligatoire. */
    public Contrat suspendre(Long id, Long agentId, String motif) {
        return Tx.call(em -> contratDao.save(
                changerStatut(id, EnumSet.of(StatutContrat.ACTIF), StatutContrat.SUSPENDU, motif, true)));
    }

    /** Réactive un contrat suspendu : {@code SUSPENDU → ACTIF} ; le motif de suspension est effacé. */
    public Contrat reactiver(Long id, Long agentId) {
        return Tx.call(em -> contratDao.save(
                changerStatut(id, EnumSet.of(StatutContrat.SUSPENDU), StatutContrat.ACTIF, null, false)));
    }

    /**
     * Résilie un contrat : {@code ACTIF} ou {@code SUSPENDU → RESILIE}, motif obligatoire.
     * Les échéances non payées passent {@code ANNULE}.
     */
    public Contrat resilier(Long id, Long agentId, String motif) {
        return Tx.call(em -> {
            Contrat c = changerStatut(id, EnumSet.of(StatutContrat.ACTIF, StatutContrat.SUSPENDU),
                    StatutContrat.RESILIE, motif, true);
            paiementService.annulerEcheancesEnAttente(c);
            return contratDao.save(c);
        });
    }

    /**
     * Charge le contrat et applique la transition vers {@code vers}, après vérification.
     * Rien n'est modifié si une règle n'est pas respectée.
     *
     * @param depuis           statuts de départ acceptés par cette action (par exemple, seul
     *                         {@code SUSPENDU} pour « réactiver », même si {@code EN_ATTENTE → ACTIF}
     *                         existe aussi : c'est l'action « valider »)
     * @param motifObligatoire vrai si le motif est exigé (il est alors enregistré sur le contrat) ;
     *                         sinon le motif du contrat est effacé
     */
    private Contrat changerStatut(Long id, Set<StatutContrat> depuis, StatutContrat vers,
                                  String motif, boolean motifObligatoire) {
        Contrat c = contratDao.findById(id)
                .orElseThrow(() -> new RegleMetierException(CONTRAT_INTROUVABLE));
        StatutContrat de = c.getStatut();
        if (!depuis.contains(de)) {
            throw transitionImpossible(de, vers);
        }
        verifierTransition(de, vers);
        c.setMotifStatut(motifObligatoire ? verifierMotif(motif) : null);
        c.setStatut(vers);
        return c;
    }

    /** Refuse toute transition absente du tableau {@link #TRANSITIONS}. */
    private static void verifierTransition(StatutContrat de, StatutContrat vers) {
        if (!TRANSITIONS.getOrDefault(de, Set.of()).contains(vers)) {
            throw transitionImpossible(de, vers);
        }
    }

    private static RegleMetierException transitionImpossible(StatutContrat de, StatutContrat vers) {
        return new RegleMetierException("Transition impossible : " + de + " → " + vers + ".");
    }

    /** Motif nettoyé de ses espaces ; 5 à 500 caractères. */
    static String verifierMotif(String motif) {
        String texte = motif == null ? "" : motif.trim();
        if (texte.length() < MOTIF_MIN) {
            throw new RegleMetierException(MOTIF_OBLIGATOIRE);
        }
        if (texte.length() > MOTIF_MAX) {
            throw new RegleMetierException(MOTIF_TROP_LONG);
        }
        return texte;
    }

    /** L'agent qui décide d'une demande devient l'agent du contrat, s'il n'en avait pas. */
    private void rattacherAgent(Contrat c, Long agentId) {
        if (c.getAgent() == null && agentId != null) {
            c.setAgent(utilisateurDao.findById(agentId)
                    .orElseThrow(() -> new RegleMetierException(AGENT_INTROUVABLE)));
        }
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
