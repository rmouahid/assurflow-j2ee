package com.assurflow.dao;

import com.assurflow.model.MessageIA;
import com.assurflow.model.RoleMessage;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Accès à l'historique des conversations avec l'assistant.
 */
public class MessageIADao extends HibernateGenericDao<MessageIA> {

    public MessageIADao() {
        super(MessageIA.class);
    }

    /**
     * Renvoie les {@code n} messages les plus récents du client {@code clientId},
     * <b>du plus ancien au plus récent</b> : l'ordre d'affichage de la conversation
     * et l'ordre attendu par le fournisseur d'IA pour le contexte.
     */
    public List<MessageIA> findDerniers(Long clientId, int n) {
        if (n <= 0) {
            return List.of();
        }
        List<MessageIA> recents = em().createQuery(
                        "SELECT m FROM MessageIA m WHERE m.client.id = :clientId"
                                + " ORDER BY m.dateCreation DESC, m.id DESC",
                        MessageIA.class)
                .setParameter("clientId", clientId)
                .setMaxResults(n)
                .getResultList();
        List<MessageIA> chronologiques = new ArrayList<>(recents);
        Collections.reverse(chronologiques);
        return chronologiques;
    }

    /**
     * Compte les messages envoyés par le client ({@code UTILISATEUR}) depuis
     * {@code depuis} ; sert à la limite de 20 questions par heure.
     */
    public long countDepuis(Long clientId, LocalDateTime depuis) {
        return em().createQuery(
                        "SELECT COUNT(m) FROM MessageIA m WHERE m.client.id = :clientId"
                                + " AND m.role = :role AND m.dateCreation >= :depuis",
                        Long.class)
                .setParameter("clientId", clientId)
                .setParameter("role", RoleMessage.UTILISATEUR)
                .setParameter("depuis", depuis)
                .getSingleResult();
    }
}
