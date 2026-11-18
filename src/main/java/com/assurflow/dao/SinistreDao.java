package com.assurflow.dao;

import com.assurflow.model.Sinistre;
import java.time.Year;
import java.util.List;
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

    /** Renvoie le prochain numéro de sinistre : {@code SIN-<année en cours>-<6 chiffres>}. */
    public String nextNumero() {
        return formater(Year.now().getValue(), nextval(SEQUENCE_NUMERO));
    }

    static String formater(int annee, long valeur) {
        return String.format("SIN-%d-%06d", annee, valeur);
    }
}
