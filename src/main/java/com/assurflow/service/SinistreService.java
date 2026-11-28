package com.assurflow.service;

import com.assurflow.dao.CommentaireSinistreDao;
import com.assurflow.dao.ContratDao;
import com.assurflow.dao.HistoriqueStatutSinistreDao;
import com.assurflow.dao.PieceJustificativeDao;
import com.assurflow.dao.SinistreDao;
import com.assurflow.dao.UtilisateurDao;
import com.assurflow.model.CommentaireSinistre;
import com.assurflow.model.Contrat;
import com.assurflow.model.Garantie;
import com.assurflow.model.HistoriqueStatutSinistre;
import com.assurflow.model.PieceJustificative;
import com.assurflow.model.Role;
import com.assurflow.model.Sinistre;
import com.assurflow.model.StatutContrat;
import com.assurflow.model.StatutSinistre;
import com.assurflow.model.Utilisateur;
import com.assurflow.service.dto.SinistreDemande;
import com.assurflow.util.AppConfig;
import com.assurflow.util.Tx;
import java.io.IOException;
import java.io.InputStream;
import java.io.PushbackInputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Sinistres : déclaration par le client puis traitement par l'agent (document de conception, 7.4)
 * et dépôt des pièces justificatives (5.3). Les règles sont écrites ici, jamais dans une servlet.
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
    static final String COMMENTAIRE_VIDE = "Le commentaire ne peut pas être vide.";
    static final String COMMENTAIRE_TROP_LONG = "Le commentaire ne doit pas dépasser 2000 caractères.";
    static final int COMMENTAIRE_MAX = 2000;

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

    static final String PIECE_STATUT =
            "Des pièces ne peuvent être ajoutées que tant que le sinistre est déclaré ou en analyse.";
    static final String PIECE_TYPE = "Seuls les fichiers PDF, JPG et PNG sont acceptés.";
    static final String PIECE_TROP_GROSSE = "Chaque fichier doit faire 5 Mo au maximum.";
    static final String PIECE_TROP_NOMBREUSES = "Un sinistre accepte 5 pièces justificatives au maximum.";
    static final String PIECE_VIDE = "Le fichier est vide.";

    /** Taille maximale d'une pièce : 5 Mo. */
    public static final long TAILLE_MAX_PIECE = 5L * 1024 * 1024;
    /** Nombre maximal de pièces par sinistre. */
    public static final int NOMBRE_MAX_PIECES = 5;

    /** Types acceptés, reconnus à leurs premiers octets. */
    private enum TypeFichier {
        PDF("application/pdf", Set.of("pdf"), new int[] {0x25, 0x50, 0x44, 0x46}),
        JPG("image/jpeg", Set.of("jpg", "jpeg"), new int[] {0xFF, 0xD8, 0xFF}),
        PNG("image/png", Set.of("png"), new int[] {0x89, 0x50, 0x4E, 0x47});

        private final String mime;
        private final Set<String> extensions;
        private final int[] signature;

        TypeFichier(String mime, Set<String> extensions, int[] signature) {
            this.mime = mime;
            this.extensions = extensions;
            this.signature = signature;
        }

        boolean correspond(byte[] debut, int lus) {
            if (lus < signature.length) {
                return false;
            }
            for (int i = 0; i < signature.length; i++) {
                if ((debut[i] & 0xFF) != signature[i]) {
                    return false;
                }
            }
            return true;
        }
    }

    private final SinistreDao sinistreDao;
    private final ContratDao contratDao;
    private final HistoriqueStatutSinistreDao historiqueDao;
    private final UtilisateurDao utilisateurDao;
    private final PieceJustificativeDao pieceDao;
    private final CommentaireSinistreDao commentaireDao;
    private final Path dossierDepot;

    public SinistreService() {
        this(new SinistreDao(), new ContratDao(), new HistoriqueStatutSinistreDao(), new UtilisateurDao(),
                new PieceJustificativeDao(), Path.of(AppConfig.get(AppConfig.UPLOAD_DIR)));
    }

    SinistreService(SinistreDao sinistreDao, ContratDao contratDao, HistoriqueStatutSinistreDao historiqueDao,
                    UtilisateurDao utilisateurDao) {
        this(sinistreDao, contratDao, historiqueDao, utilisateurDao, new PieceJustificativeDao(),
                Path.of(AppConfig.get(AppConfig.UPLOAD_DIR)));
    }

    SinistreService(SinistreDao sinistreDao, ContratDao contratDao, HistoriqueStatutSinistreDao historiqueDao,
                    UtilisateurDao utilisateurDao, PieceJustificativeDao pieceDao, Path dossierDepot) {
        this(sinistreDao, contratDao, historiqueDao, utilisateurDao, pieceDao, dossierDepot,
                new CommentaireSinistreDao());
    }

    SinistreService(SinistreDao sinistreDao, ContratDao contratDao, HistoriqueStatutSinistreDao historiqueDao,
                    UtilisateurDao utilisateurDao, PieceJustificativeDao pieceDao, Path dossierDepot,
                    CommentaireSinistreDao commentaireDao) {
        this.sinistreDao = sinistreDao;
        this.contratDao = contratDao;
        this.historiqueDao = historiqueDao;
        this.utilisateurDao = utilisateurDao;
        this.pieceDao = pieceDao;
        this.dossierDepot = dossierDepot.toAbsolutePath().normalize();
        this.commentaireDao = commentaireDao;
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

    /**
     * Ajoute un commentaire de l'agent {@code auteurId} sur le sinistre {@code id}, quel que soit
     * son statut. Un commentaire {@code visibleClient} apparaît sur la page du client ; sinon il
     * reste interne aux agents. Le texte est enregistré sans les espaces autour.
     *
     * @throws RegleMetierException texte vide ou de plus de 2000 caractères, sinistre ou agent introuvable
     */
    public CommentaireSinistre commenter(Long id, Long auteurId, String contenu, boolean visibleClient) {
        String texte = contenu == null ? "" : contenu.trim();
        if (texte.isEmpty()) {
            throw new RegleMetierException(COMMENTAIRE_VIDE);
        }
        if (texte.length() > COMMENTAIRE_MAX) {
            throw new RegleMetierException(COMMENTAIRE_TROP_LONG);
        }
        return Tx.call(em -> {
            CommentaireSinistre commentaire = new CommentaireSinistre();
            commentaire.setSinistre(charger(id));
            commentaire.setAuteur(agent(auteurId));
            commentaire.setContenu(texte);
            commentaire.setVisibleClient(visibleClient);
            commentaire.setDateCreation(LocalDateTime.now());
            commentaireDao.save(commentaire);
            return commentaire;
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

    /**
     * Ajoute une pièce justificative au sinistre {@code sinistreId} du client {@code clientId}.
     * Le type est reconnu à ses premiers octets ({@code %PDF}, {@code FF D8 FF}, {@code 89 50 4E 47}),
     * l'extension du nom d'origine devant lui correspondre ; le type MIME envoyé par le navigateur
     * n'est pas cru, celui qui est enregistré est déduit du contenu. Le fichier est écrit dans
     * {@code UPLOAD_DIR/{sinistreId}/{UUID}.{ext}} ; seul ce chemin relatif est enregistré.
     *
     * @param clientId client connecté, pris dans la session et jamais dans la requête
     * @param taille   taille annoncée par le navigateur ; la taille réellement lue est aussi contrôlée
     * @throws RegleMetierException si le sinistre n'est pas un sinistre du client (même message que
     *         s'il n'existait pas), si son statut n'est plus {@code DECLARE} ou {@code EN_ANALYSE}, s'il a
     *         déjà 5 pièces, si le fichier est vide, trop gros ou d'un type refusé ; rien n'est alors écrit
     */
    public PieceJustificative ajouterPiece(Long clientId, Long sinistreId, String nomOriginal, String typeMime,
                                           long taille, InputStream contenu) {
        return Tx.call(em -> {
            Sinistre sinistre = sinistreDao.findDetail(sinistreId)
                    .filter(s -> clientId != null && clientId.equals(s.getContrat().getClient().getId()))
                    .orElseThrow(() -> new RegleMetierException(SINISTRE_INTROUVABLE));
            if (sinistre.getStatut() != StatutSinistre.DECLARE && sinistre.getStatut() != StatutSinistre.EN_ANALYSE) {
                throw new RegleMetierException(PIECE_STATUT);
            }
            if (sinistre.getPieces().size() >= NOMBRE_MAX_PIECES) {
                throw new RegleMetierException(PIECE_TROP_NOMBREUSES);
            }
            if (taille > TAILLE_MAX_PIECE) {
                throw new RegleMetierException(PIECE_TROP_GROSSE);
            }

            String nom = nomAffichable(nomOriginal);
            PushbackInputStream flux = new PushbackInputStream(contenu, 8);
            try {
                byte[] debut = new byte[8];
                int lus = flux.readNBytes(debut, 0, debut.length);
                if (lus == 0) {
                    throw new RegleMetierException(PIECE_VIDE);
                }
                flux.unread(debut, 0, lus);
                TypeFichier type = reconnaitre(nom, debut, lus);

                String chemin = sinistre.getId() + "/" + UUID.randomUUID() + "." + extensionDe(type);
                Path fichier = dossierDepot.resolve(chemin);
                Files.createDirectories(fichier.getParent());
                try {
                    long ecrits = copier(flux, fichier);
                    PieceJustificative piece = new PieceJustificative();
                    piece.setSinistre(sinistre);
                    piece.setNomOriginal(nom);
                    piece.setCheminStockage(chemin);
                    piece.setTypeMime(type.mime);
                    piece.setTaille(ecrits);
                    pieceDao.save(piece);
                    sinistre.getPieces().add(piece);
                    return piece;
                } catch (RuntimeException | IOException e) {
                    Files.deleteIfExists(fichier);
                    throw e;
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    /**
     * Pièce {@code pieceId} si {@code role} peut la voir : un client seulement celles de ses
     * propres sinistres, un agent ou un administrateur toutes. Vide sinon, sans distinguer une
     * pièce d'un autre client d'une pièce inexistante.
     */
    public Optional<PieceJustificative> pieceAccessible(Long pieceId, Role role, Long clientId) {
        if (pieceId == null || role == null) {
            return Optional.empty();
        }
        return pieceDao.findById(pieceId).filter(p -> role != Role.CLIENT
                || (clientId != null && clientId.equals(p.getSinistre().getContrat().getClient().getId())));
    }

    /** Fichier de la pièce sur le disque, dans le dossier de dépôt. */
    public Path fichierDe(PieceJustificative piece) {
        Path fichier = dossierDepot.resolve(piece.getCheminStockage()).normalize();
        if (!fichier.startsWith(dossierDepot)) {
            throw new IllegalStateException("Chemin de pièce hors du dossier de dépôt.");
        }
        return fichier;
    }

    /** Type reconnu aux premiers octets, dont l'extension de {@code nom} doit être celle du type. */
    private static TypeFichier reconnaitre(String nom, byte[] debut, int lus) {
        int point = nom.lastIndexOf('.');
        String extension = point < 0 ? "" : nom.substring(point + 1).toLowerCase(Locale.ROOT);
        for (TypeFichier type : TypeFichier.values()) {
            if (type.correspond(debut, lus) && type.extensions.contains(extension)) {
                return type;
            }
        }
        throw new RegleMetierException(PIECE_TYPE);
    }

    private static String extensionDe(TypeFichier type) {
        return type == TypeFichier.JPG ? "jpg" : type.name().toLowerCase(Locale.ROOT);
    }

    /** Copie au plus 5 Mo ; au-delà, le fichier est refusé même si la taille annoncée était fausse. */
    private static long copier(InputStream flux, Path fichier) throws IOException {
        long total = 0;
        byte[] tampon = new byte[8192];
        try (var sortie = Files.newOutputStream(fichier)) {
            int n;
            while ((n = flux.read(tampon)) > 0) {
                total += n;
                if (total > TAILLE_MAX_PIECE) {
                    throw new RegleMetierException(PIECE_TROP_GROSSE);
                }
                sortie.write(tampon, 0, n);
            }
        }
        return total;
    }

    /** Nom d'origine sans dossier ni caractère de contrôle, limité à 255 caractères. */
    private static String nomAffichable(String brut) {
        String nom = brut == null ? "" : brut.replaceAll("\\p{Cntrl}", "");
        nom = nom.substring(Math.max(nom.lastIndexOf('/'), nom.lastIndexOf('\\')) + 1).trim();
        if (nom.isEmpty()) {
            nom = "fichier";
        }
        return nom.length() > 255 ? nom.substring(nom.length() - 255) : nom;
    }
}
