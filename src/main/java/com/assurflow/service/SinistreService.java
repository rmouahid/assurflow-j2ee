package com.assurflow.service;

import com.assurflow.dao.ContratDao;
import com.assurflow.dao.HistoriqueStatutSinistreDao;
import com.assurflow.dao.SinistreDao;
import com.assurflow.dao.UtilisateurDao;
import com.assurflow.model.Contrat;
import com.assurflow.model.Garantie;
import com.assurflow.model.HistoriqueStatutSinistre;
import com.assurflow.model.Sinistre;
import com.assurflow.model.StatutContrat;
import com.assurflow.model.StatutSinistre;
import com.assurflow.model.Utilisateur;
import com.assurflow.service.dto.SinistreDemande;
import com.assurflow.util.Tx;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Sinistres : déclaration par le client puis traitement par l'agent (document de conception, 7.4). Les règles
 * sont écrites ici, jamais dans une servlet.
 */
public class SinistreService {

    static final String CONTRAT_INTROUVABLE = "Contrat introuvable.";
    static final String CONTRAT_NON_ACTIF = "Un sinistre ne peut être déclaré que sur un contrat actif.";
    static final String GARANTIE_HORS_CONTRAT = "Cette garantie ne fait pas partie du contrat.";
    static final String DATE_HORS_PERIODE =
            "La date doit être comprise dans la période du contrat et ne pas être future.";
    static final String SINISTRE_INTROUVABLE = "Sinistre introuvable.";
    static final String AGENT_INTROUVABLE = "Agent introuvable.";
    static final String MOTIF_OBLIGATOIRE = "Le motif du refus est obligatoire.";
    static final String MOTIF_TROP_LONG = "Le motif ne doit pas dépasser 500 caractères.";
    static final String MONTANT_INVALIDE = "Le montant de l'indemnisation doit être positif.";
    static final int MOTIF_MAX = 500;

    /**
     * Transitions de statut autorisées (conception 7.4, tableau des transitions) ;
     * toute autre est refusée. {@code REFUSE} et {@code INDEMNISE} sont définitifs.
     */
    private static final Map<StatutSinistre, Set<StatutSinistre>> TRANSITIONS = new EnumMap<>(Map.of(
            StatutSinistre.DECLARE, EnumSet.of(StatutSinistre.EN_ANALYSE),
            StatutSinistre.EN_ANALYSE, EnumSet.of(StatutSinistre.ACCEPTE, StatutSinistre.REFUSE),
            StatutSinistre.ACCEPTE, EnumSet.of(StatutSinistre.INDEMNISE),
            StatutSinistre.REFUSE, EnumSet.noneOf(StatutSinistre.class),
            StatutSinistre.INDEMNISE, EnumSet.noneOf(StatutSinistre.class)));

    private final SinistreDao sinistreDao;
    private final ContratDao contratDao;
    private final HistoriqueStatutSinistreDao historiqueDao;
    private final UtilisateurDao utilisateurDao;

    public SinistreService() {
        this(new SinistreDao(), new ContratDao(), new HistoriqueStatutSinistreDao(), new UtilisateurDao());
    }

    SinistreService(SinistreDao sinistreDao, ContratDao contratDao, HistoriqueStatutSinistreDao historiqueDao,
                    UtilisateurDao utilisateurDao) {
        this.sinistreDao = sinistreDao;
        this.contratDao = contratDao;
        this.historiqueDao = historiqueDao;
        this.utilisateurDao = utilisateurDao;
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

    /**
     * L'agent prend le dossier : {@code DECLARE → EN_ANALYSE}. Il devient l'agent traitant.
     *
     * @throws RegleMetierException sinistre ou agent introuvable, ou sinistre qui n'est plus {@code DECLARE}
     */
    public Sinistre prendreEnCharge(Long id, Long agentId) {
        return Tx.call(em -> {
            Sinistre sinistre = charger(id);
            verifierTransition(sinistre.getStatut(), StatutSinistre.EN_ANALYSE);
            Utilisateur agent = agent(agentId);
            sinistre.setAgentTraitant(agent);
            return passerA(sinistre, StatutSinistre.EN_ANALYSE, agent, null);
        });
    }

    /** Accepte le sinistre : {@code EN_ANALYSE → ACCEPTE}. La date de décision est notée. */
    public Sinistre accepter(Long id, Long agentId) {
        return Tx.call(em -> {
            Sinistre sinistre = charger(id);
            verifierTransition(sinistre.getStatut(), StatutSinistre.ACCEPTE);
            Utilisateur agent = agent(agentId);
            sinistre.setDateDecision(LocalDateTime.now());
            return passerA(sinistre, StatutSinistre.ACCEPTE, agent, null);
        });
    }

    /**
     * Refuse le sinistre : {@code EN_ANALYSE → REFUSE}. Le motif est obligatoire et sera
     * visible du client ; il est aussi recopié dans l'historique.
     */
    public Sinistre refuser(Long id, Long agentId, String motif) {
        return Tx.call(em -> {
            Sinistre sinistre = charger(id);
            verifierTransition(sinistre.getStatut(), StatutSinistre.REFUSE);
            String texte = verifierMotif(motif);
            Utilisateur agent = agent(agentId);
            sinistre.setMotifRefus(texte);
            sinistre.setDateDecision(LocalDateTime.now());
            return passerA(sinistre, StatutSinistre.REFUSE, agent, texte);
        });
    }

    /**
     * Indemnise un sinistre accepté : {@code ACCEPTE → INDEMNISE}. Le montant doit être
     * positif et ne pas dépasser le plafond de la garantie moins sa franchise.
     *
     * @throws RegleMetierException transition impossible, montant absent, nul ou trop élevé
     */
    public Sinistre indemniser(Long id, Long agentId, BigDecimal montant) {
        return Tx.call(em -> {
            Sinistre sinistre = charger(id);
            verifierTransition(sinistre.getStatut(), StatutSinistre.INDEMNISE);
            if (montant == null || montant.signum() <= 0) {
                throw new RegleMetierException(MONTANT_INVALIDE);
            }
            Garantie garantie = sinistre.getGarantie();
            BigDecimal maximum = garantie.getPlafond().subtract(garantie.getFranchise());
            if (montant.compareTo(maximum) > 0) {
                throw new RegleMetierException("Le montant dépasse le plafond de la garantie moins la franchise ("
                        + euros(maximum) + ").");
            }
            Utilisateur agent = agent(agentId);
            sinistre.setMontantIndemnisation(montant);
            return passerA(sinistre, StatutSinistre.INDEMNISE, agent, euros(montant));
        });
    }

    private Sinistre charger(Long id) {
        return sinistreDao.findById(id)
                .orElseThrow(() -> new RegleMetierException(SINISTRE_INTROUVABLE));
    }

    private Utilisateur agent(Long agentId) {
        if (agentId == null) {
            throw new RegleMetierException(AGENT_INTROUVABLE);
        }
        return utilisateurDao.findById(agentId)
                .orElseThrow(() -> new RegleMetierException(AGENT_INTROUVABLE));
    }

    /**
     * Applique le nouveau statut et ajoute la ligne d'historique (ancien statut, nouveau,
     * auteur, date, commentaire). Tout a déjà été vérifié avant l'appel.
     */
    private Sinistre passerA(Sinistre sinistre, StatutSinistre nouveau, Utilisateur auteur, String commentaire) {
        HistoriqueStatutSinistre ligne = new HistoriqueStatutSinistre();
        ligne.setSinistre(sinistre);
        ligne.setAncienStatut(sinistre.getStatut());
        ligne.setNouveauStatut(nouveau);
        ligne.setAuteur(auteur);
        ligne.setDateChangement(LocalDateTime.now());
        ligne.setCommentaire(commentaire);

        sinistre.setStatut(nouveau);
        sinistreDao.save(sinistre);
        historiqueDao.save(ligne);
        return sinistre;
    }

    /** Refuse toute transition absente du tableau {@link #TRANSITIONS}. */
    private static void verifierTransition(StatutSinistre de, StatutSinistre vers) {
        if (!TRANSITIONS.getOrDefault(de, Set.of()).contains(vers)) {
            throw new RegleMetierException("Transition impossible : " + de + " → " + vers + ".");
        }
    }

    /** Motif sans les espaces autour ; obligatoire, 500 caractères au plus. */
    static String verifierMotif(String motif) {
        String texte = motif == null ? "" : motif.trim();
        if (texte.isEmpty()) {
            throw new RegleMetierException(MOTIF_OBLIGATOIRE);
        }
        if (texte.length() > MOTIF_MAX) {
            throw new RegleMetierException(MOTIF_TROP_LONG);
        }
        return texte;
    }

    /** Montant affiché dans les messages et l'historique : 1850.5 donne « 1850,50 € ». */
    static String euros(BigDecimal montant) {
        return montant.setScale(2, RoundingMode.HALF_UP).toPlainString().replace('.', ',') + " €";
    }
}
