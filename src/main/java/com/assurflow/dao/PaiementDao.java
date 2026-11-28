package com.assurflow.dao;

import com.assurflow.model.Paiement;
import com.assurflow.model.StatutPaiement;
import jakarta.persistence.LockModeType;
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
 * Accès aux échéances de paiement et références {@code PAY-2026-000001}.
 */
public class PaiementDao extends HibernateGenericDao<Paiement> {

    static final String SEQUENCE_REFERENCE = "seq_reference_paiement";

    public PaiementDao() {
        super(Paiement.class);
    }

    /** Renvoie les échéances du contrat {@code contratId}, de la plus proche à la plus lointaine. */
    public List<Paiement> findByContrat(Long contratId) {
        return requeteParContrat(contratId).getResultList();
    }

    /** Verrouille les échéances avant de les recalculer ou de les annuler. */
    public List<Paiement> findByContratPourModification(Long contratId) {
        return requeteParContrat(contratId).setLockMode(LockModeType.PESSIMISTIC_WRITE).getResultList();
    }

    private TypedQuery<Paiement> requeteParContrat(Long contratId) {
        return em().createQuery(
                        "SELECT p FROM Paiement p WHERE p.contrat.id = :contratId"
                                + " ORDER BY p.dateEcheance, p.id",
                        Paiement.class)
                .setParameter("contratId", contratId);
    }

    /**
     * Renvoie les échéances de tous les contrats du client {@code clientId}, par
     * date d'échéance ; le contrat est chargé avec, pour afficher son numéro.
     */
    public List<Paiement> findByClient(Long clientId) {
        return em().createQuery(
                        "SELECT p FROM Paiement p JOIN FETCH p.contrat c WHERE c.client.id = :clientId"
                                + " ORDER BY p.dateEcheance, p.id",
                        Paiement.class)
                .setParameter("clientId", clientId)
                .getResultList();
    }

    /** Verrouille l'échéance pendant la transaction qui enregistre son règlement. */
    public Optional<Paiement> findPourEnregistrement(Long id) {
        return Optional.ofNullable(em().find(Paiement.class, id, LockModeType.PESSIMISTIC_WRITE));
    }

    public List<Paiement> rechercher(String texte, StatutPaiement statut, boolean enRetardSeulement,
                                     int page, int taille) {
        Criteres criteres = criteres(texte, statut, enRetardSeulement);
        TypedQuery<Paiement> requete = em().createQuery(
                "SELECT p FROM Paiement p JOIN FETCH p.contrat c JOIN FETCH c.client cl"
                        + " JOIN FETCH cl.utilisateur u" + criteres.where()
                        + " ORDER BY p.dateEcheance DESC, p.id DESC",
                Paiement.class);
        criteres.parametres().forEach(requete::setParameter);
        return requete.setFirstResult(page * taille).setMaxResults(taille).getResultList();
    }

    public long compter(String texte, StatutPaiement statut, boolean enRetardSeulement) {
        Criteres criteres = criteres(texte, statut, enRetardSeulement);
        TypedQuery<Long> requete = em().createQuery(
                "SELECT COUNT(p) FROM Paiement p JOIN p.contrat c JOIN c.client cl"
                        + " JOIN cl.utilisateur u" + criteres.where(),
                Long.class);
        criteres.parametres().forEach(requete::setParameter);
        return requete.getSingleResult();
    }

    private record Criteres(String where, Map<String, Object> parametres) {
    }

    private static Criteres criteres(String texte, StatutPaiement statut, boolean enRetardSeulement) {
        List<String> conditions = new ArrayList<>();
        Map<String, Object> parametres = new LinkedHashMap<>();
        if (texte != null && !texte.isBlank()) {
            conditions.add("(LOWER(p.reference) LIKE :texte OR LOWER(c.numero) LIKE :texte"
                    + " OR LOWER(cl.numeroClient) LIKE :texte"
                    + " OR LOWER(CONCAT(u.prenom, ' ', u.nom)) LIKE :texte"
                    + " OR LOWER(CONCAT(u.nom, ' ', u.prenom)) LIKE :texte)");
            parametres.put("texte", "%" + texte.trim().toLowerCase(Locale.ROOT) + "%");
        }
        if (statut != null) {
            conditions.add("p.statut = :statut");
            parametres.put("statut", statut);
        }
        if (enRetardSeulement) {
            conditions.add("p.statut = :enAttente AND p.dateEcheance < :aujourdhui");
            parametres.put("enAttente", StatutPaiement.EN_ATTENTE);
            parametres.put("aujourdhui", LocalDate.now());
        }
        String where = conditions.isEmpty() ? "" : " WHERE " + String.join(" AND ", conditions);
        return new Criteres(where, parametres);
    }

    /** Renvoie la prochaine référence de paiement : {@code PAY-<année en cours>-<6 chiffres>}. */
    public String nextReference() {
        return formater(Year.now().getValue(), nextval(SEQUENCE_REFERENCE));
    }

    static String formater(int annee, long valeur) {
        return String.format("PAY-%d-%06d", annee, valeur);
    }
}
