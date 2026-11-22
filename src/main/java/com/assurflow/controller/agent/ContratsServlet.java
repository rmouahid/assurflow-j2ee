package com.assurflow.controller.agent;

import com.assurflow.controller.BaseServlet;
import com.assurflow.dao.ClientDao;
import com.assurflow.dao.ContratDao;
import com.assurflow.dao.PaiementDao;
import com.assurflow.dao.SinistreDao;
import com.assurflow.dao.TypeAssuranceDao;
import com.assurflow.model.Client;
import com.assurflow.model.Contrat;
import com.assurflow.model.FrequencePaiement;
import com.assurflow.model.Garantie;
import com.assurflow.model.StatutContrat;
import com.assurflow.model.TypeAssurance;
import com.assurflow.service.ContratService;
import com.assurflow.service.RegleMetierException;
import com.assurflow.service.dto.ContratDemande;
import com.assurflow.service.dto.ContratFiltre;
import com.assurflow.util.Page;
import com.assurflow.util.Params;
import com.assurflow.validation.ContratValidator;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.StringJoiner;

/**
 * Contrats côté agent (et admin, qui a accès à {@code /agent/*}) :
 * {@code /agent/contrats}, la recherche paginée, {@code /agent/contrats/{id}}, la fiche
 * d'un contrat, {@code POST /agent/contrats/{id}/{action}}, ses changements de statut, et
 * {@code /agent/contrats/nouveau}, la création d'un contrat pour un client, et
 * {@code /agent/contrats/{id}/modifier}, sa modification, et
 * {@code POST /agent/contrats/{id}/renouveler}, son renouvellement.
 *
 * <p>Paramètres de la liste, tous facultatifs et conservés dans l'URL :
 * {@code q} (numéro de contrat, numéro client, nom ou prénom), {@code type}
 * (identifiant du type), {@code statut}, {@code du} et {@code au} (date de début,
 * {@code AAAA-MM-JJ}), {@code page} (à partir de 0). Une valeur illisible est ignorée.
 */
@WebServlet("/agent/contrats/*")
public class ContratsServlet extends BaseServlet {

    private static final String VUE_LISTE = "agent/contrats";
    private static final String VUE_FICHE = "agent/contrat";
    private static final String VUE_FORMULAIRE = "agent/contrat-form";
    private static final String NOUVEAU = "nouveau";
    private static final String MODIFIER = "modifier";
    private static final String RENOUVELER = "renouveler";

    static final String CLIENT_INTROUVABLE = "Client introuvable.";
    static final String NON_MODIFIABLE = "Ce contrat ne peut plus être modifié.";

    /** Format des dates affichées ; les JSP l'utilisent par {@code ${date.format(formatDate)}}. */
    static final DateTimeFormatter FORMAT_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** Actions de changement de statut et leur message de réussite. */
    static final Map<String, String> ACTIONS = Map.of(
            "activer", "Le contrat a été validé ; ses échéances ont été créées.",
            "refuser", "La demande a été refusée.",
            "suspendre", "Le contrat a été suspendu.",
            "reactiver", "Le contrat a été réactivé.",
            "resilier", "Le contrat a été résilié ; ses échéances non payées ont été annulées.");

    private final ContratService contratService = new ContratService();
    private final ContratDao contratDao = new ContratDao();
    private final TypeAssuranceDao typeAssuranceDao = new TypeAssuranceDao();
    private final PaiementDao paiementDao = new PaiementDao();
    private final SinistreDao sinistreDao = new SinistreDao();
    private final ClientDao clientDao = new ClientDao();
    private final ContratValidator validator = new ContratValidator();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        List<String> segments = segments(req);
        if (segments.isEmpty()) {
            afficherListe(req, resp);
        } else if (segments.equals(List.of(NOUVEAU))) {
            afficherNouveau(req, resp);
        } else if (segments.size() == 2 && segments.get(1).equals(MODIFIER)) {
            afficherModification(req, resp, Params.entier(segments.get(0)));
        } else if (segments.size() == 1) {
            afficherFiche(req, resp, Params.entier(segments.get(0)));
        } else {
            notFound(resp);
        }
    }

    /**
     * {@code POST /agent/contrats/{id}/{action}} : changement de statut ({@code activer},
     * {@code refuser}, {@code suspendre}, {@code reactiver}, {@code resilier}), paramètre
     * {@code motif} pour les trois actions qui l'exigent. Les règles sont vérifiées par
     * {@code ContratService} : une transition interdite (même par un POST forgé) affiche
     * son message sans rien modifier. Retour sur la fiche dans tous les cas.
     */
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        List<String> segments = segments(req);
        if (segments.equals(List.of(NOUVEAU))) {
            creerContrat(req, resp);
            return;
        }
        Long id = segments.size() == 2 ? Params.entier(segments.get(0)) : null;
        String action = segments.size() == 2 ? segments.get(1) : "";
        if (id != null && action.equals(MODIFIER)) {
            modifierContrat(req, resp, id);
            return;
        }
        if (id != null && action.equals(RENOUVELER)) {
            renouvelerContrat(req, resp, id);
            return;
        }
        if (id == null || !ACTIONS.containsKey(action)) {
            notFound(resp);
            return;
        }
        Long agentId = utilisateurCourant(req).id();
        String motif = req.getParameter("motif");
        try {
            switch (action) {
                case "activer" -> contratService.activer(id, agentId);
                case "refuser" -> contratService.refuser(id, agentId, motif);
                case "suspendre" -> contratService.suspendre(id, agentId, motif);
                case "reactiver" -> contratService.reactiver(id, agentId);
                default -> contratService.resilier(id, agentId, motif);
            }
            flash(req, "success", ACTIONS.get(action));
        } catch (RegleMetierException e) {
            flash(req, "danger", e.getMessage());
        }
        redirect(req, resp, "/agent/contrats/" + id);
    }

    /**
     * {@code GET /agent/contrats/nouveau} : formulaire de création. {@code ?client={id}}
     * préremplit le numéro client (lien depuis la fiche client) ; {@code ?type={id}}
     * affiche les garanties du type choisi (le changement de type recharge la page,
     * sans JavaScript). {@code numeroClient} conserve le numéro déjà saisi.
     */
    private void afficherNouveau(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        String numeroClient = Params.texte(req.getParameter("numeroClient"));
        if (numeroClient == null) {
            numeroClient = clientDao.findById(Params.entier(req.getParameter("client")))
                    .map(Client::getNumeroClient)
                    .orElse("");
        }
        Map<String, String> valeurs = new LinkedHashMap<>();
        valeurs.put("numeroClient", numeroClient);
        valeurs.put("dateDebut", LocalDate.now().toString());
        valeurs.put("dateFin", "");
        valeurs.put("frequencePaiement", "");
        TypeAssurance type = typeActif(Params.entier(req.getParameter("type")));
        afficherFormulaire(req, resp, type, Set.of(), valeurs, new LinkedHashMap<>());
    }

    /**
     * {@code POST /agent/contrats/nouveau} : {@code ContratValidator} pour les champs,
     * recherche du client par son numéro, puis {@code ContratService.creer(d, agentId)}.
     * Le contrat naît {@code EN_ATTENTE}, rattaché à l'agent connecté ; redirection vers sa fiche.
     */
    private void creerContrat(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        String numeroClient = normaliserNumero(req.getParameter("numeroClient"));
        Long typeId = Params.entier(req.getParameter("type"));
        Set<Long> garantieIds = garantiesCochees(req);
        String dateFinSaisie = Params.texte(req.getParameter("dateFin"));
        LocalDate dateDebut = Params.date(req.getParameter("dateDebut"));
        LocalDate dateFin = Params.date(dateFinSaisie);
        FrequencePaiement frequence = frequence(req.getParameter("frequencePaiement"));

        Map<String, String> erreurs = validator.validerAgent(
                numeroClient, typeId, garantieIds, dateDebut, dateFin, dateFinSaisie, frequence);
        Optional<Client> client = numeroClient == null ? Optional.empty() : clientDao.findByNumero(numeroClient);
        if (numeroClient != null && client.isEmpty()) {
            erreurs.put("numeroClient", CLIENT_INTROUVABLE);
        }
        if (erreurs.isEmpty()) {
            try {
                Contrat contrat = contratService.creer(new ContratDemande(
                        client.get().getId(), typeId, garantieIds, dateDebut, dateFin, frequence),
                        utilisateurCourant(req).id());
                flash(req, "success", "Le contrat " + contrat.getNumero()
                        + " a été créé. Il est en attente de validation.");
                redirect(req, resp, "/agent/contrats/" + contrat.getId());
                return;
            } catch (RegleMetierException e) {
                erreurs.put("formulaire", e.getMessage());
            }
        }

        Map<String, String> valeurs = new LinkedHashMap<>();
        valeurs.put("numeroClient", numeroClient == null ? "" : numeroClient);
        for (String champ : List.of("dateDebut", "dateFin", "frequencePaiement")) {
            String texte = Params.texte(req.getParameter(champ));
            valeurs.put(champ, texte == null ? "" : texte);
        }
        afficherFormulaire(req, resp, typeActif(typeId), garantieIds, valeurs, erreurs);
    }

    /**
     * Affiche {@code agent/contrat-form.jsp}, réutilisable pour la modification.
     *
     * @param type      type choisi, avec ses garanties ; {@code null} tant qu'aucun type n'est choisi
     * @param selection identifiants des garanties cochées
     */
    private void afficherFormulaire(HttpServletRequest req, HttpServletResponse resp, TypeAssurance type,
                                    Set<Long> selection, Map<String, String> valeurs,
                                    Map<String, String> erreurs) throws ServletException, IOException {
        req.setAttribute("titreFormulaire", "Nouveau contrat");
        req.setAttribute("actionFormulaire", "/agent/contrats/nouveau");
        req.setAttribute("boutonFormulaire", "Créer le contrat");
        req.setAttribute("modification", false);
        req.setAttribute("garantiesSeules", false);
        rendreFormulaire(req, resp, type, selection, valeurs, erreurs);
    }

    /**
     * Rend {@code agent/contrat-form.jsp} ; les attributs de mode ({@code titreFormulaire},
     * {@code actionFormulaire}, {@code boutonFormulaire}, {@code modification},
     * {@code garantiesSeules}) sont posés par l'appelant.
     */
    private void rendreFormulaire(HttpServletRequest req, HttpServletResponse resp, TypeAssurance type,
                                  Set<Long> selection, Map<String, String> valeurs,
                                  Map<String, String> erreurs) throws ServletException, IOException {
        List<Garantie> garanties = type == null ? List.of() : type.getGarantiesDisponibles().stream()
                .filter(Garantie::isActif)
                .sorted(Comparator.comparing(Garantie::getNom))
                .toList();
        req.setAttribute("types", typeAssuranceDao.findActifs());
        req.setAttribute("type", type);
        req.setAttribute("garanties", garanties);
        req.setAttribute("selection", selection);
        req.setAttribute("valeurs", valeurs);
        req.setAttribute("erreurs", erreurs);
        render(req, resp, VUE_FORMULAIRE);
    }

    /**
     * {@code POST /agent/contrats/{id}/renouveler} : {@code ContratService.renouveler}, puis
     * redirection vers le nouveau contrat ; en cas de refus, retour sur la fiche avec le message.
     */
    private void renouvelerContrat(HttpServletRequest req, HttpServletResponse resp, Long id)
            throws IOException {
        try {
            Contrat nouveau = contratService.renouveler(id, utilisateurCourant(req).id());
            flash(req, "success", "Le contrat " + nouveau.getNumero()
                    + " a été créé en renouvellement. Il est en attente de validation.");
            redirect(req, resp, "/agent/contrats/" + nouveau.getId());
        } catch (RegleMetierException e) {
            flash(req, "danger", e.getMessage());
            redirect(req, resp, "/agent/contrats/" + id);
        }
    }

    /**
     * {@code GET /agent/contrats/{id}/modifier} : formulaire prérempli avec le contrat.
     * {@code EN_ATTENTE} : tout est modifiable ({@code ?type=} change de type) ;
     * {@code ACTIF} : seules les garanties, les autres champs sont désactivés ;
     * autre statut : retour sur la fiche avec un message.
     */
    private void afficherModification(HttpServletRequest req, HttpServletResponse resp, Long id)
            throws ServletException, IOException {
        Optional<Contrat> trouve = contratDao.findFiche(id);
        if (trouve.isEmpty()) {
            notFound(resp);
            return;
        }
        Contrat contrat = trouve.get();
        if (!estModifiable(contrat)) {
            flash(req, "danger", NON_MODIFIABLE);
            redirect(req, resp, "/agent/contrats/" + id);
            return;
        }
        boolean enAttente = contrat.getStatut() == StatutContrat.EN_ATTENTE;
        Long typeDemande = enAttente ? Params.entier(req.getParameter("type")) : null;
        boolean changementDeType = typeDemande != null && !typeDemande.equals(contrat.getTypeAssurance().getId());
        TypeAssurance type = changementDeType ? typeActif(typeDemande) : typeDuContrat(contrat);

        Set<Long> selection = new LinkedHashSet<>();
        if (!changementDeType) {
            contrat.getGaranties().forEach(g -> selection.add(g.getId()));
        }
        Map<String, String> valeurs = new LinkedHashMap<>();
        valeurs.put("numeroClient", contrat.getClient().getNumeroClient());
        valeurs.put("dateDebut", contrat.getDateDebut().toString());
        valeurs.put("dateFin", contrat.getDateFin().toString());
        valeurs.put("frequencePaiement", contrat.getFrequencePaiement().name());
        poserModeModification(req, contrat);
        rendreFormulaire(req, resp, type, selection, valeurs, new LinkedHashMap<>());
    }

    /**
     * {@code POST /agent/contrats/{id}/modifier} : vérification des champs, puis
     * {@code ContratService.modifier}, qui applique les règles selon le statut (même pour
     * un POST forgé qui enverrait des dates sur un contrat actif).
     */
    private void modifierContrat(HttpServletRequest req, HttpServletResponse resp, Long id)
            throws ServletException, IOException {
        Optional<Contrat> trouve = contratDao.findFiche(id);
        if (trouve.isEmpty()) {
            notFound(resp);
            return;
        }
        Contrat contrat = trouve.get();
        if (!estModifiable(contrat)) {
            flash(req, "danger", NON_MODIFIABLE);
            redirect(req, resp, "/agent/contrats/" + id);
            return;
        }
        Long typeId = Params.entier(req.getParameter("type"));
        Set<Long> garantieIds = garantiesCochees(req);
        String dateFinSaisie = Params.texte(req.getParameter("dateFin"));
        LocalDate dateDebut = Params.date(req.getParameter("dateDebut"));
        LocalDate dateFin = Params.date(dateFinSaisie);
        FrequencePaiement frequence = frequence(req.getParameter("frequencePaiement"));
        boolean actif = contrat.getStatut() == StatutContrat.ACTIF;

        Map<String, String> erreurs = actif
                ? validator.validerGaranties(garantieIds)
                : validator.validerAgent(contrat.getClient().getNumeroClient(), typeId, garantieIds,
                        dateDebut, dateFin, dateFinSaisie, frequence);
        if (erreurs.isEmpty()) {
            try {
                contratService.modifier(id, new ContratDemande(contrat.getClient().getId(), typeId,
                        garantieIds, dateDebut, dateFin, frequence), utilisateurCourant(req).id());
                flash(req, "success", actif
                        ? "Les garanties ont été modifiées ; la prime et les échéances en attente ont été recalculées."
                        : "Le contrat a été modifié.");
                redirect(req, resp, "/agent/contrats/" + id);
                return;
            } catch (RegleMetierException e) {
                erreurs.put("formulaire", e.getMessage());
            }
        }

        Map<String, String> valeurs = new LinkedHashMap<>();
        valeurs.put("numeroClient", contrat.getClient().getNumeroClient());
        if (actif) {
            valeurs.put("dateDebut", contrat.getDateDebut().toString());
            valeurs.put("dateFin", contrat.getDateFin().toString());
            valeurs.put("frequencePaiement", contrat.getFrequencePaiement().name());
        } else {
            for (String champ : List.of("dateDebut", "dateFin", "frequencePaiement")) {
                String texte = Params.texte(req.getParameter(champ));
                valeurs.put(champ, texte == null ? "" : texte);
            }
        }
        TypeAssurance type = actif || typeId == null || typeId.equals(contrat.getTypeAssurance().getId())
                ? typeDuContrat(contrat) : typeActif(typeId);
        poserModeModification(req, contrat);
        rendreFormulaire(req, resp, type, garantieIds, valeurs, erreurs);
    }

    /** Seuls les contrats {@code EN_ATTENTE} et {@code ACTIF} se modifient (le service le revérifie). */
    private static boolean estModifiable(Contrat contrat) {
        return contrat.getStatut() == StatutContrat.EN_ATTENTE || contrat.getStatut() == StatutContrat.ACTIF;
    }

    private void poserModeModification(HttpServletRequest req, Contrat contrat) {
        req.setAttribute("titreFormulaire", "Modifier le contrat " + contrat.getNumero());
        req.setAttribute("actionFormulaire", "/agent/contrats/" + contrat.getId() + "/modifier");
        req.setAttribute("boutonFormulaire", "Enregistrer les modifications");
        req.setAttribute("modification", true);
        req.setAttribute("garantiesSeules", contrat.getStatut() == StatutContrat.ACTIF);
        req.setAttribute("contrat", contrat);
    }

    /** Type du contrat avec ses garanties disponibles, même s'il a été désactivé depuis. */
    private TypeAssurance typeDuContrat(Contrat contrat) {
        return typeAssuranceDao.findAvecGaranties(contrat.getTypeAssurance().getId()).orElse(null);
    }

    /** Type actif avec ses garanties, ou {@code null} si absent, inconnu ou inactif. */
    private TypeAssurance typeActif(Long id) {
        return typeAssuranceDao.findAvecGaranties(id).filter(TypeAssurance::isActif).orElse(null);
    }

    /** Numéro client saisi, sans espaces et en majuscules ({@code cli-000001} → {@code CLI-000001}). */
    static String normaliserNumero(String brut) {
        String texte = Params.texte(brut);
        return texte == null ? null : texte.toUpperCase(Locale.ROOT);
    }

    /** Identifiants des cases {@code garanties} cochées ; les valeurs illisibles sont ignorées. */
    private static Set<Long> garantiesCochees(HttpServletRequest req) {
        Set<Long> ids = new LinkedHashSet<>();
        String[] valeurs = req.getParameterValues("garanties");
        if (valeurs != null) {
            for (String valeur : valeurs) {
                Long id = Params.entier(valeur);
                if (id != null) {
                    ids.add(id);
                }
            }
        }
        return ids;
    }

    /** Fréquence saisie ({@code MENSUELLE}…), ou {@code null} si absente ou inconnue. */
    static FrequencePaiement frequence(String brut) {
        String texte = Params.texte(brut);
        if (texte == null) {
            return null;
        }
        try {
            return FrequencePaiement.valueOf(texte);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * {@code /agent/contrats/{id}} : fiche complète du contrat. Tout est chargé ici
     * (contrat, garanties, échéances, sinistres, renouvellement) : la JSP ne fait
     * aucune requête. Un identifiant inexistant ou illisible donne 404.
     */
    private void afficherFiche(HttpServletRequest req, HttpServletResponse resp, Long id)
            throws ServletException, IOException {
        Optional<Contrat> contrat = contratDao.findFiche(id);
        if (contrat.isEmpty()) {
            notFound(resp);
            return;
        }
        List<Garantie> garanties = contrat.get().getGaranties().stream()
                .sorted(Comparator.comparing(Garantie::getNom))
                .toList();
        req.setAttribute("contrat", contrat.get());
        req.setAttribute("garanties", garanties);
        req.setAttribute("echeances", paiementDao.findByContrat(id));
        req.setAttribute("sinistres", sinistreDao.findByContrat(id));
        Contrat renouvellement = contratDao.findRenouvellement(id).orElse(null);
        req.setAttribute("renouvellement", renouvellement);
        req.setAttribute("renouvelable",
                contratService.peutEtreRenouvele(contrat.get(), renouvellement != null, LocalDate.now()));
        req.setAttribute("formatDate", FORMAT_DATE);
        render(req, resp, VUE_FICHE);
    }

    /** {@code /agent/contrats} : filtres, tableau des contrats et pagination. */
    private void afficherListe(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        Map<String, String> valeurs = valeursFiltres(req);
        ContratFiltre filtre = new ContratFiltre(
                valeurs.get("q"),
                Params.entier(valeurs.get("type")),
                statut(valeurs.get("statut")),
                Params.date(valeurs.get("du")),
                Params.date(valeurs.get("au")));
        int numero = Params.page(req.getParameter("page"));

        List<Contrat> contrats = contratDao.rechercher(filtre, numero, Page.TAILLE);
        Page<Contrat> page = new Page<>(contrats, numero, Page.TAILLE, contratDao.compter(filtre));

        req.setAttribute("page", page);
        req.setAttribute("valeurs", valeurs);
        req.setAttribute("filtresUrl", parametresUrl(valeurs));
        req.setAttribute("types", typeAssuranceDao.findAll());
        req.setAttribute("statuts", StatutContrat.values());
        req.setAttribute("formatDate", FORMAT_DATE);
        render(req, resp, VUE_LISTE);
    }

    /**
     * Filtres lisibles de la requête, pour le formulaire et l'URL de pagination.
     * Un statut inconnu est retiré, pour ne pas le réafficher ni le transmettre.
     */
    private static Map<String, String> valeursFiltres(HttpServletRequest req) {
        Map<String, String> valeurs = new LinkedHashMap<>();
        for (String champ : List.of("q", "type", "statut", "du", "au")) {
            String texte = Params.texte(req.getParameter(champ));
            valeurs.put(champ, texte == null ? "" : texte);
        }
        if (statut(valeurs.get("statut")) == null) {
            valeurs.put("statut", "");
        }
        return valeurs;
    }

    /** Statut saisi ({@code ACTIF}…), ou {@code null} si absent ou inconnu (jamais d'erreur 500). */
    static StatutContrat statut(String brut) {
        String texte = Params.texte(brut);
        if (texte == null) {
            return null;
        }
        try {
            return StatutContrat.valueOf(texte);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * Partie {@code ?q=…&statut=…} de l'URL qui conserve les filtres renseignés, valeurs
     * encodées ; vide sans filtre. Sert de base aux liens de pagination.
     */
    static String parametresUrl(Map<String, String> valeurs) {
        StringJoiner parametres = new StringJoiner("&", "?", "");
        parametres.setEmptyValue("");
        valeurs.forEach((champ, valeur) -> {
            if (valeur != null && !valeur.isEmpty()) {
                parametres.add(champ + "=" + URLEncoder.encode(valeur, StandardCharsets.UTF_8));
            }
        });
        return parametres.toString();
    }
}
