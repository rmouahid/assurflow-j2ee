package com.assurflow.dao;

import com.assurflow.model.Sinistre;
import com.assurflow.model.StatutSinistre;
import com.assurflow.model.TypeSinistre;
import jakarta.persistence.TypedQuery;
import java.time.Year;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Accès aux sinistres et numérotation {@code SIN-2026-000001}.
 */
public class SinistreDao extends HibernateGenericDao<Sinistre> {

    static final String SEQUENCE_NUMERO = "seq_numero_sinistre";

    public SinistreDao() {
        super(Sinistre.class);
    }

    /**
     * Renvoie les sinistres des contrats du client {@code clientId}, du plus
     * récemment déclaré au plus ancien.
     */
    public List<Sinistre> findByClient(Long clientId) {
        return em().createQuery(
                        "SELECT s FROM Sinistre s WHERE s.contrat.client.id = :clientId"
                                + " ORDER BY s.dateDeclaration DESC, s.id DESC",
                        Sinistre.class)
                .setParameter("clientId", clientId)
                .getResultList();
    }

    /**
     * Renvoie les sinistres des contrats du client {@code clientId}, du plus récemment
     * déclaré au plus ancien, avec leur contrat déjà chargé, pour la fiche client de l'agent.
     */
    public List<Sinistre> findByClientAvecContrat(Long clientId) {
        return em().createQuery(
                        "SELECT s FROM Sinistre s JOIN FETCH s.contrat c WHERE c.client.id = :clientId"
                                + " ORDER BY s.dateDeclaration DESC, s.id DESC",
                        Sinistre.class)
                .setParameter("clientId", clientId)
                .getResultList();
    }

    /**
     * Renvoie les sinistres du contrat {@code contratId}, du plus récemment déclaré au
     * plus ancien, avec la garantie concernée déjà chargée.
     */
    public List<Sinistre> findByContrat(Long contratId) {
        return em().createQuery(
                        "SELECT s FROM Sinistre s JOIN FETCH s.garantie WHERE s.contrat.id = :contratId"
                                + " ORDER BY s.dateDeclaration DESC, s.id DESC",
                        Sinistre.class)
                .setParameter("contratId", contratId)
                .getResultList();
    }

    /** Renvoie le sinistre de numéro {@code numero} ({@code SIN-2026-000001}). */
    public Optional<Sinistre> findByNumero(String numero) {
        if (numero == null) {
            return Optional.empty();
        }
        return em().createQuery("SELECT s FROM Sinistre s WHERE s.numero = :numero", Sinistre.class)
                .setParameter("numero", numero)
                .getResultStream()
                .findFirst();
    }

    /**
     * Renvoie le sinistre {@code id} avec son contrat, sa garantie et ses pièces
     * déjà chargés, pour la page de détail. Un sinistre sans pièce est trouvé aussi.
     */
    public Optional<Sinistre> findDetail(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return em().createQuery(
                        "SELECT DISTINCT s FROM Sinistre s"
                                + " JOIN FETCH s.contrat"
                                + " JOIN FETCH s.garantie"
                                + " LEFT JOIN FETCH s.pieces"
                                + " WHERE s.id = :id",
                        Sinistre.class)
                .setParameter("id", id)
                .getResultStream()
                .findFirst();
    }

    /**
     * Page {@code page} (à partir de 0) des sinistres qui correspondent aux filtres, pour la
     * liste de l'agent : les {@code DECLARE} d'abord (ils attendent qu'un agent les prenne),
     * puis du plus récemment déclaré au plus ancien. Contrat, client et agent traitant sont
     * déjà chargés pour la liste.
     *
     * @param mesDossiers vrai pour ne garder que les sinistres dont {@code agentId} est l'agent traitant
     */
    public List<Sinistre> rechercher(String texte, StatutSinistre statut, TypeSinistre type,
                                     Boolean mesDossiers, Long agentId, int page, int taille) {
        Map<String, Object> params = new HashMap<>();
        TypedQuery<Sinistre> requete = em().createQuery(
                "SELECT s FROM Sinistre s"
                        + " JOIN FETCH s.contrat c"
                        + " JOIN FETCH c.client cl"
                        + " JOIN FETCH cl.utilisateur u"
                        + " LEFT JOIN FETCH s.agentTraitant a"
                        + where(texte, statut, type, mesDossiers, agentId, params)
                        + " ORDER BY CASE WHEN s.statut = com.assurflow.model.StatutSinistre.DECLARE THEN 0 ELSE 1 END,"
                        + " s.dateDeclaration DESC, s.id DESC",
                Sinistre.class);
        params.forEach(requete::setParameter);
        return requete
                .setFirstResult(page * taille)
                .setMaxResults(taille)
                .getResultList();
    }

    /** Nombre de sinistres avec les mêmes filtres que {@link #rechercher}, pour la pagination. */
    public long compter(String texte, StatutSinistre statut, TypeSinistre type, Boolean mesDossiers, Long agentId) {
        Map<String, Object> params = new HashMap<>();
        TypedQuery<Long> requete = em().createQuery(
                "SELECT COUNT(s) FROM Sinistre s"
                        + " JOIN s.contrat c"
                        + " JOIN c.client cl"
                        + " JOIN cl.utilisateur u"
                        + where(texte, statut, type, mesDossiers, agentId, params),
                Long.class);
        params.forEach(requete::setParameter);
        return requete.getSingleResult();
    }

    /**
     * Clause WHERE des filtres renseignés (vide s'il n'y en a aucun) ; remplit {@code params}.
     * Le texte cherche dans le numéro du sinistre, le numéro du contrat et le nom du client.
     */
    static String where(String texte, StatutSinistre statut, TypeSinistre type, Boolean mesDossiers,
                        Long agentId, Map<String, Object> params) {
        List<String> conditions = new ArrayList<>();
        if (texte != null && !texte.isBlank()) {
            conditions.add("(LOWER(s.numero) LIKE :texte OR LOWER(c.numero) LIKE :texte"
                    + " OR LOWER(CONCAT(u.prenom, ' ', u.nom)) LIKE :texte"
                    + " OR LOWER(CONCAT(u.nom, ' ', u.prenom)) LIKE :texte)");
            params.put("texte", "%" + texte.trim().toLowerCase() + "%");
        }
        if (statut != null) {
            conditions.add("s.statut = :statut");
            params.put("statut", statut);
        }
        if (type != null) {
            conditions.add("s.typeSinistre = :type");
            params.put("type", type);
        }
        if (Boolean.TRUE.equals(mesDossiers)) {
            conditions.add("s.agentTraitant.id = :agentId");
            params.put("agentId", agentId);
        }
        return conditions.isEmpty() ? "" : " WHERE " + String.join(" AND ", conditions);
    }

    /** Renvoie le prochain numéro de sinistre : {@code SIN-<année en cours>-<6 chiffres>}. */
    public String nextNumero() {
        return formater(Year.now().getValue(), nextval(SEQUENCE_NUMERO));
    }

    static String formater(int annee, long valeur) {
        return String.format("SIN-%d-%06d", annee, valeur);
    }
}
