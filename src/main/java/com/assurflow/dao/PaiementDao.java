package com.assurflow.dao;

import com.assurflow.model.Paiement;
import java.time.Year;
import java.util.List;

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
        return em().createQuery(
                        "SELECT p FROM Paiement p WHERE p.contrat.id = :contratId"
                                + " ORDER BY p.dateEcheance, p.id",
                        Paiement.class)
                .setParameter("contratId", contratId)
                .getResultList();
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

    /** Renvoie la prochaine référence de paiement : {@code PAY-<année en cours>-<6 chiffres>}. */
    public String nextReference() {
        return formater(Year.now().getValue(), nextval(SEQUENCE_REFERENCE));
    }

    static String formater(int annee, long valeur) {
        return String.format("PAY-%d-%06d", annee, valeur);
    }
}
