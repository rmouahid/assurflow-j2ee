package com.assurflow.dao;

import com.assurflow.model.Contrat;
import com.assurflow.model.StatutContrat;
import com.assurflow.service.dto.ContratFiltre;
import jakarta.persistence.TypedQuery;
import java.time.LocalDate;
import java.time.Year;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Accès aux contrats et numérotation {@code CTR-2026-000001}.
 */
public class ContratDao extends HibernateGenericDao<Contrat> {

    static final String SEQUENCE_NUMERO = "seq_numero_contrat";

    public ContratDao() {
        super(Contrat.class);
    }

    /** Renvoie les contrats du client {@code clientId}, du plus récent au plus ancien. */
    public List<Contrat> findByClient(Long clientId) {
        return em().createQuery(
                        "SELECT c FROM Contrat c WHERE c.client.id = :clientId"
                                + " ORDER BY c.dateCreation DESC, c.id DESC",
                        Contrat.class)
                .setParameter("clientId", clientId)
                .getResultList();
    }

    /**
     * Renvoie les contrats du client {@code clientId}, du plus récent au plus ancien,
     * avec leur type déjà chargé, pour la fiche client de l'agent.
     */
    public List<Contrat> findByClientAvecType(Long clientId) {
        return em().createQuery(
                        "SELECT c FROM Contrat c JOIN FETCH c.typeAssurance"
                                + " WHERE c.client.id = :clientId"
                                + " ORDER BY c.dateCreation DESC, c.id DESC",
                        Contrat.class)
                .setParameter("clientId", clientId)
                .getResultList();
    }

    /** Renvoie le contrat de numéro {@code numero} ({@code CTR-2026-000001}). */
    public Optional<Contrat> findByNumero(String numero) {
        if (numero == null) {
            return Optional.empty();
        }
        return em().createQuery("SELECT c FROM Contrat c WHERE c.numero = :numero", Contrat.class)
                .setParameter("numero", numero)
                .getResultStream()
                .findFirst();
    }

    /**
     * Renvoie le contrat {@code id} avec son client, l'utilisateur du client, son
     * type et ses garanties déjà chargés, pour la page de détail.
     */
    public Optional<Contrat> findDetail(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return em().createQuery(
                        "SELECT DISTINCT c FROM Contrat c"
                                + " JOIN FETCH c.client cl"
                                + " JOIN FETCH cl.utilisateur"
                                + " JOIN FETCH c.typeAssurance"
                                + " LEFT JOIN FETCH c.garanties"
                                + " WHERE c.id = :id",
                        Contrat.class)
                .setParameter("id", id)
                .getResultStream()
                .findFirst();
    }

    /**
     * Renvoie le contrat {@code id} pour la fiche de l'agent : comme {@link #findDetail},
     * plus l'agent et le contrat d'origine, pour que la JSP n'ait aucune requête à faire.
     */
    public Optional<Contrat> findFiche(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return em().createQuery(
                        "SELECT DISTINCT c FROM Contrat c"
                                + " JOIN FETCH c.client cl"
                                + " JOIN FETCH cl.utilisateur"
                                + " JOIN FETCH c.typeAssurance"
                                + " LEFT JOIN FETCH c.garanties"
                                + " LEFT JOIN FETCH c.agent"
                                + " LEFT JOIN FETCH c.contratOrigine"
                                + " WHERE c.id = :id",
                        Contrat.class)
                .setParameter("id", id)
                .getResultStream()
                .findFirst();
    }

    /**
     * Contrats échus à expirer : {@code ACTIF} ou {@code SUSPENDU} dont la date de fin est
     * passée ({@code dateFin < aujourdhui} ; un contrat qui finit aujourd'hui est encore valable).
     */
    public List<Contrat> findEchus(LocalDate aujourdhui) {
        return em().createQuery(
                        "SELECT c FROM Contrat c WHERE c.statut IN :statuts AND c.dateFin < :aujourdhui",
                        Contrat.class)
                .setParameter("statuts", List.of(StatutContrat.ACTIF, StatutContrat.SUSPENDU))
                .setParameter("aujourdhui", aujourdhui)
                .getResultList();
    }

    /** Renvoie le contrat qui renouvelle le contrat {@code contratOrigineId}, s'il existe. */
    public Optional<Contrat> findRenouvellement(Long contratOrigineId) {
        if (contratOrigineId == null) {
            return Optional.empty();
        }
        return em().createQuery(
                        "SELECT c FROM Contrat c WHERE c.contratOrigine.id = :origineId", Contrat.class)
                .setParameter("origineId", contratOrigineId)
                .getResultStream()
                .findFirst();
    }

    /**
     * Renvoie la page {@code page} (à partir de 0) des contrats qui correspondent au
     * filtre, du plus récent au plus ancien, avec leur client, l'utilisateur du client
     * et leur type déjà chargés pour la liste.
     */
    public List<Contrat> rechercher(ContratFiltre f, int page, int taille) {
        Criteres criteres = criteres(f);
        TypedQuery<Contrat> requete = em().createQuery(
                "SELECT c FROM Contrat c"
                        + " JOIN FETCH c.client cl"
                        + " JOIN FETCH cl.utilisateur u"
                        + " JOIN FETCH c.typeAssurance t"
                        + criteres.where()
                        + " ORDER BY c.dateCreation DESC, c.id DESC",
                Contrat.class);
        criteres.parametres().forEach(requete::setParameter);
        return requete
                .setFirstResult(page * taille)
                .setMaxResults(taille)
                .getResultList();
    }

    /** Nombre total de contrats qui correspondent au filtre, pour la pagination. */
    public long compter(ContratFiltre f) {
        Criteres criteres = criteres(f);
        TypedQuery<Long> requete = em().createQuery(
                "SELECT COUNT(c) FROM Contrat c"
                        + " JOIN c.client cl"
                        + " JOIN cl.utilisateur u"
                        + criteres.where(),
                Long.class);
        criteres.parametres().forEach(requete::setParameter);
        return requete.getSingleResult();
    }

    /**
     * Clause {@code WHERE} d'une recherche et ses paramètres nommés.
     *
     * @param where      vide, ou {@code " WHERE …"}
     * @param parametres valeur de chaque paramètre {@code :nom} de la clause
     */
    record Criteres(String where, Map<String, Object> parametres) {
    }

    /**
     * Construit la clause {@code WHERE} à partir des critères renseignés. Les valeurs
     * saisies ne sont jamais concaténées dans la requête : elles passent toutes par
     * des paramètres nommés.
     */
    static Criteres criteres(ContratFiltre f) {
        List<String> conditions = new ArrayList<>();
        Map<String, Object> parametres = new LinkedHashMap<>();
        if (f.texte() != null && !f.texte().isBlank()) {
            conditions.add("(LOWER(c.numero) LIKE :texte"
                    + " OR LOWER(cl.numeroClient) LIKE :texte"
                    + " OR LOWER(CONCAT(u.prenom, ' ', u.nom)) LIKE :texte"
                    + " OR LOWER(CONCAT(u.nom, ' ', u.prenom)) LIKE :texte)");
            parametres.put("texte", "%" + f.texte().trim().toLowerCase(Locale.ROOT) + "%");
        }
        if (f.typeId() != null) {
            conditions.add("c.typeAssurance.id = :typeId");
            parametres.put("typeId", f.typeId());
        }
        if (f.statut() != null) {
            conditions.add("c.statut = :statut");
            parametres.put("statut", f.statut());
        }
        if (f.debutApres() != null) {
            conditions.add("c.dateDebut >= :debutApres");
            parametres.put("debutApres", f.debutApres());
        }
        if (f.debutAvant() != null) {
            conditions.add("c.dateDebut <= :debutAvant");
            parametres.put("debutAvant", f.debutAvant());
        }
        String where = conditions.isEmpty() ? "" : " WHERE " + String.join(" AND ", conditions);
        return new Criteres(where, parametres);
    }

    /** Renvoie le prochain numéro de contrat : {@code CTR-<année en cours>-<6 chiffres>}. */
    public String nextNumero() {
        return formater(Year.now().getValue(), nextval(SEQUENCE_NUMERO));
    }

    static String formater(int annee, long valeur) {
        return String.format("CTR-%d-%06d", annee, valeur);
    }
}
