package com.assurflow.dao;

import com.assurflow.model.Contrat;
import java.time.Year;
import java.util.List;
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

    /** Renvoie le prochain numéro de contrat : {@code CTR-<année en cours>-<6 chiffres>}. */
    public String nextNumero() {
        return formater(Year.now().getValue(), nextval(SEQUENCE_NUMERO));
    }

    static String formater(int annee, long valeur) {
        return String.format("CTR-%d-%06d", annee, valeur);
    }
}
